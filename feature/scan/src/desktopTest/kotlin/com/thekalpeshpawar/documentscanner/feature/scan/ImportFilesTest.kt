package com.thekalpeshpawar.documentscanner.feature.scan

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toOkioPath

class ImportFilesTest {
    private val folder = Files.createTempDirectory("import").toFile()
    private val store = FilePageImageStore(folder.resolve("store").toOkioPath(), DefaultDispatcherProvider())
    private val documents = FakeDocuments(FakeImageStore())
    private val detector = object : QuadDetector {
        override suspend fun detect(image: ImageRef): Result<CropQuad, DataError.Local> = error("Detection is turned off")
    }

    @AfterTest
    fun deleteFiles() {
        folder.deleteRecursively()
    }

    @Test
    fun damagedFilesAreSkippedWhileDetectionIsTurnedOff() = runTest {
        val good = image("good.jpg", "jpg")
        val damaged = folder.resolve("damaged.png").apply { writeBytes(image("whole.png", "png").readBytes().copyOf(60)) }
        val missing = folder.resolve("missing.jpg")
        val importer = PageImporter(store, detector, FakeScheduler(), FakeSettings(detectsEdges = false), documents, Clock.System) { TimeZone.UTC }
        val result = importer.import(listOf(good, damaged, missing, folder).map(::FileImageSource), null) {}
        assertThat(result).isEqualTo(ImportResult.Finished(skipped = 3))
        assertThat(documents.pages.value.map { it.cropQuad }).containsExactly(CropQuad.FULL)
        assertThat(folder.resolve("store/pages").list().orEmpty().toList()).containsExactly(documents.pages.value.single().id.value)
    }

    @Test
    fun missingFileIsNotOpened() = runTest {
        assertThat(FileImageSource(folder.resolve("missing.jpg")).open()).isNull()
    }

    @Test
    fun fileDialogShowsOnlySupportedEndings() {
        listOf("a.jpg", "a.JPEG", "scan.1.png", "a.webp", "a.bmp").forEach { assertThat(hasSupportedSuffix(it), it).isTrue() }
        listOf("a.heic", "a.gif", "a.tiff", "jpg", "a.jpg.txt", "a.", "").forEach { assertThat(hasSupportedSuffix(it), it).isFalse() }
    }

    private fun image(name: String, format: String): File = folder.resolve(name).also {
        ImageIO.write(BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), format, it)
    }
}
