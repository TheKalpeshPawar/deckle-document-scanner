package com.thekalpeshpawar.documentscanner.core.data

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.database.open
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class RepositoriesIntegrationTest {
    private val start = Instant.fromEpochMilliseconds(1_000)
    private val later = Instant.fromEpochMilliseconds(9_000)
    private val clock = object : Clock {
        override fun now(): Instant = later
    }
    private val database = testDatabaseBuilder().open()
    private val dispatchers = DefaultDispatcherProvider()
    private val images = RecordingImageStore()
    private val documents = RoomDocumentRepository(database.documentDao(), images, clock, dispatchers)
    private val search = RoomSearchRepository(database.searchDao(), dispatchers)
    private val cloudEntries = RoomCloudEntryRepository(database.cloudEntryDao())
    private val bill = DocumentId("bill")
    private val linked = SyncState.downloaded(DriveFileId("file"), DriveVersion(7))

    @AfterTest
    fun closeDatabase() = database.close()

    @Test
    fun everyPageFieldIsReadBack() = runTest {
        val quad = CropQuad.ordered(
            listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.9f, 0.2f), NormalizedPoint(0.8f, 0.9f), NormalizedPoint(0.2f, 0.8f)),
        ).getOrNull()!!
        val page = page("p", 0).copy(
            cropQuad = quad,
            warped = ImageRef("p/warped.jpg"),
            transform = PageTransform(
                keystone = Keystone(quad),
                fineRotation = FineRotation.create(-3.5f).getOrNull()!!,
                rotation = Rotation.CLOCKWISE_270,
                flipHorizontal = true,
                filter = PageFilter.SHARPEN,
            ),
            ocr = OcrState.Done(""),
        )
        documents.createDocument(document("bill", "Bill"), listOf(page))
        assertThat(documents.observePages(bill).first()).containsExactly(page)
    }

    @Test
    fun everySyncStateIsReadBack() = runTest {
        add("bill", 1)
        listOf(SyncState.AwaitingFirstUpload, linked, SyncState.LocalOnly).forEach { state ->
            documents.updateSync(bill) { state }
            assertThat(documents.observeDocument(bill).first()?.sync).isEqualTo(state)
        }
    }

    @Test
    fun singlePageIsReadById() = runTest {
        add("bill", 2)
        assertThat(documents.page(PageId("bill-1")).getOrNull()?.id).isEqualTo(PageId("bill-1"))
        assertThat(documents.page(PageId("none"))).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
    }

    @Test
    fun onlyEditsOfPagesMakeADraft() = runTest {
        suspend fun isDraft() = documents.observeDocument(bill).first()?.isDraft
        add("bill", 3)
        documents.updateSync(bill) { linked }
        documents.rename(bill, name("Rent"))
        documents.updatePage(PageId("bill-0")) { it.copy(ocr = OcrState.Done("x")) }
        documents.movePage(bill, 1, 1)
        assertThat(isDraft()).isEqualTo(false)
        listOf<suspend () -> Unit>(
            { documents.updatePage(PageId("bill-0")) { it.withFilter(PageFilter.SHARPEN, later) } },
            { documents.movePage(bill, 0, 1) },
            { documents.appendPages(bill, listOf(page("x", 0))) },
            { documents.deletePage(PageId("x")) },
        ).forEachIndexed { index, edit ->
            edit()
            assertThat(isDraft(), "edit $index").isEqualTo(true)
            documents.rename(bill, name("Name $index"))
            assertThat(isDraft(), "renamed draft").isEqualTo(true)
            val before = documents.observeDocument(bill).first()
            documents.finishDraft(bill)
            assertThat(documents.observeDocument(bill).first()).isEqualTo(before?.copy(draft = DraftState.NONE))
        }
        assertThat(documents.finishDraft(DocumentId("none"))).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
    }

    @Test
    fun appendedPagesContinueTheNumbering() = runTest {
        add("bill", 2)
        documents.appendPages(bill, listOf(page("x", 0), page("y", 0)))
        assertThat(pageOrder()).containsExactly("bill-0" to 0, "bill-1" to 1, "x" to 2, "y" to 3)
    }

    @Test
    fun waitingPagesAreListedAndInterruptedOnesWaitAgain() = runTest {
        val recognition = RoomOcrRepository(database.documentDao())
        add("bill", 4)
        documents.updatePage(PageId("bill-0")) { it.copy(ocr = OcrState.Done("x")) }
        documents.updatePage(PageId("bill-1")) { it.copy(ocr = OcrState.Running) }
        documents.updatePage(PageId("bill-2")) { it.copy(ocr = OcrState.Failed) }
        assertThat(recognition.waitingPages.first()).containsExactly(PageId("bill-3"))
        assertThat(recognition.unfinishedPageCount.first()).isEqualTo(2)
        recognition.resetInterruptedPages()
        assertThat(recognition.waitingPages.first()).containsExactly(PageId("bill-1"), PageId("bill-3"))
    }

    @Test
    fun allPagesAreChangedInOneStep() = runTest {
        add("bill", 3)
        documents.updateSync(bill) { linked }
        documents.updatePage(PageId("bill-1")) { it.copy(warped = ImageRef("old")) }
        documents.updatePages(bill) { page ->
            if (page.index == 2) page else page.copy(id = PageId("other"), index = 9, warped = null).withFilter(PageFilter.SHARPEN, later)
        }
        val pages = documents.observePages(bill).first()
        assertThat(pages.map { it.id.value to it.transform.filter }).containsExactly(
            "bill-0" to PageFilter.SHARPEN, "bill-1" to PageFilter.SHARPEN, "bill-2" to PageFilter.ORIGINAL,
        )
        assertThat(pages[1].warped).isNull()
        assertThat(documents.observeDocument(bill).first()?.updatedAt).isEqualTo(later)
        assertThat(documents.updatePages(DocumentId("none")) { it }).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
    }

    @Test
    fun movedPagesStayContiguous() = runTest {
        add("bill", 3)
        documents.movePage(bill, 0, 2)
        assertThat(pageOrder()).containsExactly("bill-1" to 0, "bill-2" to 1, "bill-0" to 2)
    }

    @Test
    fun movingOutsideTheDocumentIsRejected() = runTest {
        add("bill", 2)
        assertThat(documents.movePage(bill, 0, 5)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(pageOrder()).containsExactly("bill-0" to 0, "bill-1" to 1)
    }

    @Test
    fun deletedPageClosesTheGapAndItsImages() = runTest {
        add("bill", 3)
        assertThat(documents.deletePage(PageId("bill-1"))).isEqualTo(Result.Success(Unit))
        assertThat(images.deleted).isEmpty()
        documents.finishDraft(bill)
        assertThat(images.deleted).containsExactly(ImageRef("bill-1/original.jpg"))
        assertThat(pageOrder()).containsExactly("bill-0" to 0, "bill-2" to 1)
    }

    @Test
    fun deletingTheLastPageDeletesTheDocument() = runTest {
        add("bill", 1)
        documents.deletePage(PageId("bill-0"))
        assertThat(documents.observeDocument(bill).first()).isNull()
    }

    @Test
    fun deletedDocumentLosesAllImages() = runTest {
        add("bill", 2)
        assertThat(documents.deleteDocument(bill)).isEqualTo(Result.Success(Unit))
        assertThat(images.deleted).containsExactly(ImageRef("bill-0/original.jpg"), ImageRef("bill-1/original.jpg"))
        assertThat(documents.deleteDocument(bill)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
    }

    @Test
    fun newCropDeletesOnlyTheReplacedWarpedImage() = runTest {
        add("bill", 1)
        val id = PageId("bill-0")
        listOf("first", "second").forEach { file ->
            documents.updatePage(id) { it.withConfirmedCrop(CropQuad.FULL, ImageRef(file), later) }
        }
        documents.updatePage(id) { it.withFilter(PageFilter.GRAYSCALE, later) }
        assertThat(images.deleted).containsExactly(ImageRef("first"))
    }

    @Test
    fun failedFileDeletionStillDeletesTheDocument() = runTest {
        add("bill", 1)
        images.deleteResult = Result.Error(DataError.Local.UNKNOWN)
        assertThat(documents.deleteDocument(bill)).isEqualTo(Result.Success(Unit))
        assertThat(documents.observeDocument(bill).first()).isNull()
    }

    @Test
    fun renameUpdatesTimeAndPendingUpload() = runTest {
        add("bill", 1, linked)
        documents.rename(bill, name("New"))
        val saved = documents.observeDocument(bill).first()!!
        assertThat(saved.name.value).isEqualTo("New")
        assertThat(saved.updatedAt).isEqualTo(later)
        assertThat(pendingChange()).isEqualTo(PendingChange.INFO)
    }

    @Test
    fun renameToTheSameNameChangesNothing() = runTest {
        add("bill", 1, linked)
        documents.rename(bill, name("bill"))
        assertThat(documents.observeDocument(bill).first()).isEqualTo(document("bill", "bill", linked))
    }

    @Test
    fun editedPageNeedsContentUpload() = runTest {
        add("bill", 1, linked)
        documents.updatePage(PageId("bill-0")) { it.withFilter(PageFilter.GRAYSCALE, later) }
        assertThat(pendingChange()).isEqualTo(PendingChange.CONTENT)
        assertThat(documents.observeDocument(bill).first()?.updatedAt).isEqualTo(later)
    }

    @Test
    fun recognisedTextKeepsLastModifiedTime() = runTest {
        add("bill", 1, linked)
        documents.updatePage(PageId("bill-0")) { it.withOcr(OcrState.Running, later) }
        assertThat(pendingChange()).isEqualTo(PendingChange.NONE)
        documents.updatePage(PageId("bill-0")) { it.withOcr(OcrState.Done("gst"), later) }
        assertThat(pendingChange()).isEqualTo(PendingChange.OCR_TEXT)
        assertThat(documents.observeDocument(bill).first()?.updatedAt).isEqualTo(start)
    }

    @Test
    fun simultaneousEditsOfOnePageAreBothKept() = runTest {
        add("bill", 1)
        val id = PageId("bill-0")
        val edits = List(20) { async(dispatchers.default) { documents.updatePage(id) { it.withRotation(it.transform.rotation.turnedClockwise(), later) } } }
        edits.awaitAll()
        documents.updatePage(id) { it.withRotation(it.transform.rotation.turnedClockwise(), later) }
        assertThat(documents.observePages(bill).first().single().transform.rotation).isEqualTo(Rotation.CLOCKWISE_90)
    }

    @Test
    fun repeatedIdFailsWithoutPartialData() = runTest {
        add("bill", 1)
        assertThat(documents.appendPages(bill, listOf(page("new", 0), page("bill-0", 0)))).isEqualTo(Result.Error(DataError.Local.UNKNOWN))
        assertThat(pageOrder()).containsExactly("bill-0" to 0)
    }

    @Test
    fun documentsAreSortedByNameOrTime() = runTest {
        add("b", 1)
        add("A", 2)
        documents.rename(DocumentId("b"), name("béta"))
        assertThat(names(DocumentSortOrder.NAME_ASC)).containsExactly("A", "béta")
        assertThat(names(DocumentSortOrder.LAST_MODIFIED_DESC)).containsExactly("béta", "A")
    }

    @Test
    fun searchGroupsPagesUnderTheirDocument() = runTest {
        add("bill", 3)
        add("total", 1)
        listOf("bill-2", "bill-0").forEach { id -> documents.updatePage(PageId(id)) { it.withOcr(OcrState.Done("the total"), later) } }
        val results = search.search("total").first()
        assertThat(results.map { it.document.id.value to it.matchesName }).containsExactly("total" to true, "bill" to false)
        assertThat(results[1].pages.map { it.index }).containsExactly(0, 2)
        assertThat(results[1].pages[0].snippet.highlights).containsExactly(4..8)
        assertThat(search.unrecognisedPageCount.first()).isEqualTo(2)
    }

    @Test
    fun blankSearchFindsNothing() = runTest {
        add("bill", 1)
        assertThat(search.search("  ").first()).isEmpty()
    }

    @Test
    fun removedCloudEntryIsGone() = runTest {
        val entries = listOf("a", "b").map { CloudEntry(DriveFileId(it), DriveVersion(1), name(it), 1) }
        cloudEntries.replaceAll(entries)
        cloudEntries.remove(DriveFileId("a"))
        assertThat(cloudEntries.entries.first()).containsExactly(entries[1])
    }

    private suspend fun add(id: String, pageCount: Int, sync: SyncState = SyncState.LocalOnly) =
        documents.createDocument(document(id, id, sync), List(pageCount) { page("$id-$it", it) })

    private suspend fun pageOrder() = documents.observePages(bill).first().map { it.id.value to it.index }

    private suspend fun names(order: DocumentSortOrder) = documents.observeDocuments(order).first().map { it.document.name.value }

    private suspend fun pendingChange() = (documents.observeDocument(bill).first()?.sync as SyncState.Linked).pendingChange

    private fun name(value: String) = DocumentName.create(value).getOrNull()!!

    private fun document(id: String, name: String, sync: SyncState = SyncState.LocalOnly) =
        Document(DocumentId(id), name(name), start, start, sync)

    private fun page(id: String, index: Int) =
        Page.captured(PageId(id), bill, index, ImageRef("$id/original.jpg"), CropQuad.FULL, start)
}
