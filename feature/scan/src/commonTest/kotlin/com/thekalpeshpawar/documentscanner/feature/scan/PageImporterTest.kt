package com.thekalpeshpawar.documentscanner.feature.scan

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import okio.Buffer
import okio.ForwardingSource

class PageImporterTest {
    private val images = FakeImageStore()
    private val documents = FakeDocuments(images)
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-12-25T23:30:00Z")
    }

    /** Reports the content "damaged" as unreadable. */
    private val detector = object : QuadDetector {
        override suspend fun detect(image: ImageRef): Result<CropQuad, DataError.Local> =
            if (images.files[image] == "damaged") Result.Error(DataError.Local.UNSUPPORTED_FORMAT) else Result.Success(CropQuad.FULL)
    }
    private val settings = FakeSettings()
    private val importer = PageImporter(images, detector, FakeScheduler(), settings, documents, clock) { TimeZone.of("Asia/Kolkata") }

    @Test
    fun pagesKeepTheChosenOrderWhenLaterImagesAreReadFirst() = runTest {
        val slow = waitingSource("a")
        val progress = mutableListOf<ImportProgress>()
        val job = launch { importer.import(listOf(slow) + sources("b", "c"), null) { progress += it } }
        runCurrent()
        assertThat(progress).isEmpty()
        slow.gate.complete(Unit)
        job.join()
        assertThat(documents.contents(progress.last().documentId)).containsExactly("a", "b", "c")
        assertThat(progress.map { it.saved.size }).containsExactly(1, 2, 3)
    }

    @Test
    fun newDocumentIsNamedInLocalTime() = runTest {
        importer.import(sources("a"), null) {}
        assertThat(documents.documents.value.values.map { it.name.value }).containsExactly("Scan 2026-12-26 05:00")
    }

    @Test
    fun newPagesGetTheDefaultFilter() = runTest {
        settings.updateAppPreferences { it.copy(defaultFilter = PageFilter.AUTO_ENHANCE) }
        importer.import(sources("a", "b"), null) {}
        assertThat(documents.pages.value.map { it.transform.filter }).containsExactly(PageFilter.AUTO_ENHANCE, PageFilter.AUTO_ENHANCE)
    }

    @Test
    fun unusableImagesAreSkippedWithoutLeftovers() = runTest {
        val result = importer.import(sources("unsupported", "a", null, "damaged", "b"), null) {}
        assertThat(result).isEqualTo(ImportResult.Finished(skipped = 3))
        assertThat(documents.contents(documents.documents.value.keys.single())).containsExactly("a", "b")
        assertThat(images.files.values.toList()).containsExactly("a", "b")
        assertThat(documents.documents.value.values.single().isDraft).isEqualTo(true)
    }

    @Test
    fun noDocumentIsCreatedWhenEveryImageIsSkipped() = runTest {
        assertThat(importer.import(sources(null, "damaged"), null) {}).isEqualTo(ImportResult.Finished(skipped = 2))
        assertThat(documents.documents.value.keys).isEmpty()
    }

    @Test
    fun fullStorageUndoesOnlyThisImport() = runTest {
        val target = existingDocument("old")
        images.failingContent = "c"
        val result = importer.import(sources("a", "b", "c", "d"), target) {}
        assertThat(result).isEqualTo(ImportResult.Undone(DataError.Local.DISK_FULL))
        assertThat(documents.contents(target)).containsExactly("old")
        assertThat(images.files.values.toList()).containsExactly("old")
    }

    @Test
    fun storageFailureIsNotReportedAsSkippedFile() = runTest {
        images.failingContent = "a"
        images.saveError = DataError.Local.UNKNOWN
        assertThat(importer.import(sources("a"), null) {}).isEqualTo(ImportResult.Undone(DataError.Local.UNKNOWN))
    }

    @Test
    fun failedDatabaseWriteDeletesTheStoredImages() = runTest {
        documents.addError = DataError.Local.UNKNOWN
        assertThat(importer.import(sources("a", "b"), null) {}).isEqualTo(ImportResult.Undone(DataError.Local.UNKNOWN))
        assertThat(images.files.keys).isEmpty()
    }

    @Test
    fun cancellingRemovesSavedAndPreparedPages() = runTest {
        val target = existingDocument("old")
        val job = launch { importer.import(sources("a") + waitingSource("b") + sources("c"), target) {} }
        runCurrent()
        assertThat(documents.contents(target)).containsExactly("old", "a")
        job.cancelAndJoin()
        assertThat(documents.contents(target)).containsExactly("old")
        assertThat(images.files.values.toList()).containsExactly("old")
    }

    @Test
    fun onlyTwoFilesAreReadAtOnce() = runTest {
        var reading = 0
        var most = 0
        val gate = CompletableDeferred<Unit>()
        val source = ImageSource {
            most = maxOf(most, ++reading)
            gate.await()
            reading--
            Buffer().writeUtf8("a")
        }
        val job = launch { importer.import(List(5) { source }, null) {} }
        runCurrent()
        gate.complete(Unit)
        job.join()
        assertThat(most).isEqualTo(2)
        assertThat(documents.pages.value.size).isEqualTo(5)
    }

    @Test
    fun cancellingStopsInTheMiddleOfAFile() = runTest {
        var reads = 0
        val job = launch(start = CoroutineStart.LAZY) {
            val endless = object : ForwardingSource(Buffer()) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    check(++reads < 100) { "The file is still read" }
                    if (reads == 3) coroutineContext.cancel()
                    sink.writeByte(0)
                    return 1
                }
            }
            importer.import(listOf(ImageSource { endless }), null) {}
        }
        job.join()
        assertThat(reads).isEqualTo(3)
        assertThat(images.files.keys).isEmpty()
    }

    private suspend fun existingDocument(content: String): DocumentId {
        importer.import(sources(content), null) {}
        return documents.documents.value.keys.single()
    }
}
