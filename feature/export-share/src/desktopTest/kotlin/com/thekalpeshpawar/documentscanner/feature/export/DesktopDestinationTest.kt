package com.thekalpeshpawar.documentscanner.feature.export

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath

class DesktopDestinationTest {
    private val root = Files.createTempDirectory("destination").toFile()
    private val target = root.resolve("target").apply { mkdir() }

    @AfterTest
    fun deleteFiles() {
        root.deleteRecursively()
    }

    private fun exported(name: String, text: String = name): ExportedFile {
        val file = root.resolve(name).apply { writeText(text) }
        return ExportedFile(file.toOkioPath(), "type", file.length())
    }

    private fun names() = target.list()!!.sorted()

    @Test
    fun fileReplacesTheChosenOneCompletely() = runTest {
        val file = target.resolve("Bill.pdf").apply { writeText("a much longer earlier text") }
        assertThat(FileDestination(file).save(listOf(exported("x.pdf", "new")))).isInstanceOf<Result.Success<SavedExport>>()
        assertThat(file.readText()).isEqualTo("new")
        assertThat(names()).containsExactly("Bill.pdf")
    }

    @Test
    fun failedCopyKeepsTheEarlierFile() = runTest {
        val file = target.resolve("Bill.pdf").apply { writeText("earlier") }
        val missing = ExportedFile(root.resolve("none.pdf").toOkioPath(), "type", 1)
        assertThat(FileDestination(file).save(listOf(missing))).isInstanceOf<Result.Error<*>>()
        assertThat(file.readText()).isEqualTo("earlier")
        assertThat(names()).containsExactly("Bill.pdf")
    }

    @Test
    fun folderKeepsFilesWithTheSameNameAndDiscardsOnlyItsOwn() = runTest {
        target.resolve("Bill 1.jpg").writeText("earlier")
        val destination = FolderDestination(target)
        destination.save(listOf(exported("Bill 1.jpg"), exported("Bill 2.jpg")))
        assertThat(names()).containsExactly("Bill 1 (2).jpg", "Bill 1.jpg", "Bill 2.jpg")
        destination.discard()
        assertThat(names()).containsExactly("Bill 1.jpg")
        assertThat(target.resolve("Bill 1.jpg").readText()).isEqualTo("earlier")
    }

    @Test
    fun discardedFileIsDeletedOnlyWhenItIsNew() = runTest {
        target.resolve("old.pdf").writeText("earlier")
        listOf("old.pdf", "new.pdf").forEach { name ->
            FileDestination(target.resolve(name)).run {
                save(listOf(exported("x.pdf")))
                discard()
            }
        }
        assertThat(names()).containsExactly("old.pdf")
    }

    @Test
    fun missingEndingIsAddedWithoutReplacingAFile() {
        assertThat(File(target, "Bill.PDF").withEnding("pdf").name).isEqualTo("Bill.PDF")
        assertThat(File(target, "Bill v1.2").withEnding("pdf").name).isEqualTo("Bill v1.2.pdf")
        target.resolve("Bill.pdf").writeText("earlier")
        assertThat(File(target, "Bill").withEnding("pdf").name).isEqualTo("Bill (2).pdf")
    }
}
