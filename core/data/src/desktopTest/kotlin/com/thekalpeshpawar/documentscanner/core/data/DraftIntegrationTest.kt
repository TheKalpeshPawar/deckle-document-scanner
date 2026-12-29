package com.thekalpeshpawar.documentscanner.core.data

import androidx.room3.Room
import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase
import com.thekalpeshpawar.documentscanner.core.database.open
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.image.storage.toPageJpeg
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.Path.Companion.toOkioPath

/** Drafts with a database file and image files, as they are on a device. */
class DraftIntegrationTest {
    private val folder: File = Files.createTempDirectory("drafts").toFile()
    private val dispatchers = DefaultDispatcherProvider()
    private val images = FilePageImageStore(folder.toOkioPath(), dispatchers)
    private var now = Instant.fromEpochSeconds(100)
    private val clock = object : Clock {
        override fun now(): Instant = this@DraftIntegrationTest.now
    }
    private var database = openDatabase()
    private val dao get() = database.documentDao()
    private val documents get() = RoomDocumentRepository(dao, images, clock, dispatchers)
    private val bill = DocumentId("bill")
    private val synced = SyncState.downloaded(DriveFileId("file"), DriveVersion(3))
    private val picture = DecodedImage(BufferedImage(30, 40, BufferedImage.TYPE_INT_RGB))

    @AfterTest
    fun close() {
        database.close()
        folder.deleteRecursively()
    }

    private fun openDatabase() = Room.databaseBuilder<DocumentScannerDatabase>(File(folder, "documents.db").path).open()

    private fun test(block: suspend () -> Unit) = runBlocking { block() }

    private fun restartApp() {
        database.close()
        database = openDatabase()
        now = Instant.fromEpochSeconds(now.epochSeconds + 1000)
    }

    private fun name(text: String) = checkNotNull(DocumentName.create(text).getOrNull())

    private suspend fun page(id: String): Page {
        val original = checkNotNull(images.saveOriginal(PageId(id), Buffer().write(picture.toPageJpeg(90).bytes)).getOrNull())
        return Page.captured(PageId(id), bill, 0, original, CropQuad.FULL, now)
    }

    private suspend fun crop(id: String) {
        val warped = checkNotNull(images.saveWarped(PageId(id), picture).getOrNull())
        documents.updatePage(PageId(id)) { it.withConfirmedCrop(CropQuad.FULL, warped, now) }
    }

    private suspend fun document() = documents.observeDocument(bill).first()

    private suspend fun pages() = documents.observePages(bill).first()

    private fun files() = File(folder, "pages").walk().filter { it.isFile }.map { it.relativeTo(folder).invariantSeparatorsPath }.toList()

    private fun imagesOf(pages: List<Page>) = pages.flatMap { listOfNotNull(it.original.path, it.warped?.path) }.toTypedArray()

    /** Stores a finished document with the pages "a", "b" and "c"; "a" is cropped. */
    private suspend fun finished(sync: SyncState = synced) {
        documents.createDocument(Document(bill, name("Bill"), now, now, SyncState.LocalOnly, DraftState.NEW), listOf(page("a"), page("b"), page("c")))
        crop("a")
        documents.updatePage(PageId("a")) { it.copy(ocr = OcrState.Done("total")) }
        documents.finishDraft(bill)
        documents.updateSync(bill) { sync }
    }

    /** Makes every kind of edit, with restarts of the app between them. */
    private suspend fun editEverything() {
        crop("a")
        restartApp()
        documents.updatePages(bill) { it.withFilter(PageFilter.SHARPEN, now) }
        crop("a")
        documents.movePage(bill, 0, 2)
        restartApp()
        documents.appendPages(bill, listOf(page("d")))
        documents.deletePage(PageId("b"))
        restartApp()
    }

    @Test
    fun draftKeepsAllEditsAcrossRestarts() = test {
        finished()
        editEverything()
        assertThat(document()?.draft).isEqualTo(DraftState.EDITED)
        assertThat(pages().map { it.id.value to it.transform.filter }).isEqualTo(
            listOf("c" to PageFilter.SHARPEN, "a" to PageFilter.SHARPEN, "d" to PageFilter.ORIGINAL),
        )
        assertThat(pages().all { images.load(it.warped ?: it.original).getOrNull() != null }).isEqualTo(true)
    }

    @Test
    fun discardBringsTheLastFinishedVersionBack() = test {
        finished()
        val before = document()
        val pages = pages()
        editEverything()
        documents.discardDraft(bill)
        assertThat(document()).isEqualTo(before)
        assertThat(pages()).isEqualTo(pages)
        assertThat(files()).containsExactlyInAnyOrder(*imagesOf(pages))
        assertThat(dao.savedPages("bill")).isEmpty()
        documents.discardDraft(bill)
        assertThat(pages()).isEqualTo(pages)
    }

    @Test
    fun discardReturnsToTheLatestFinishedVersion() = test {
        finished()
        editEverything()
        documents.finishDraft(bill)
        val pages = pages()
        assertThat(files()).containsExactlyInAnyOrder(*imagesOf(pages))
        assertThat(dao.savedVersion("bill")).isNull()
        crop("a")
        documents.deletePage(PageId("d"))
        documents.discardDraft(bill)
        assertThat(pages()).isEqualTo(pages)
        assertThat(files()).containsExactlyInAnyOrder(*imagesOf(pages))
    }

    @Test
    fun discardedNewDocumentIsGoneWithItsImages() = test {
        documents.createDocument(Document(bill, name("Bill"), now, now, SyncState.LocalOnly, DraftState.NEW), listOf(page("a")))
        crop("a")
        restartApp()
        assertThat(document()?.draft).isEqualTo(DraftState.NEW)
        documents.discardDraft(bill)
        assertThat(document()).isNull()
        assertThat(files()).isEmpty()
    }

    @Test
    fun deletedDraftLeavesNoImagesOfEitherVersion() = test {
        finished()
        editEverything()
        documents.deleteDocument(bill)
        assertThat(files()).isEmpty()
        assertThat(dao.savedVersion("bill")).isNull()
        assertThat(dao.savedPages("bill")).isEmpty()
        finished()
        crop("a")
        listOf("a", "b", "c").forEach { documents.deletePage(PageId(it)) }
        assertThat(document()).isNull()
        assertThat(files()).isEmpty()
    }

    @Test
    fun newNameOfADraftIsKeptAndUploadedAfterDiscarding() = test {
        finished()
        documents.deletePage(PageId("b"))
        documents.rename(bill, name("Rent"))
        documents.discardDraft(bill)
        assertThat(document()?.name).isEqualTo(name("Rent"))
        assertThat(document()?.updatedAt).isEqualTo(now)
        assertThat((document()?.sync as SyncState.Linked).pendingChange).isEqualTo(PendingChange.INFO)
        assertThat(pages().size).isEqualTo(3)
    }

    @Test
    fun recognitionThatRanDuringTheEditStartsAgain() = test {
        finished()
        documents.updatePage(PageId("b")) { it.copy(ocr = OcrState.Running) }
        documents.deletePage(PageId("c"))
        documents.updatePage(PageId("b")) { it.copy(ocr = OcrState.Done("late")) }
        documents.discardDraft(bill)
        assertThat(pages().map { it.ocr }).isEqualTo(listOf(OcrState.Done("total"), OcrState.Pending, OcrState.Pending))
    }

    @Test
    fun replacedDraftLeavesOnlyTheNewPages() = test {
        finished()
        editEverything()
        val sync = RoomSyncRepository(dao, images)
        sync.replace(bill, StoredDocument(Document(bill, name("Drive"), now, now, synced), listOf(page("x"))))
        assertThat(document()?.draft).isEqualTo(DraftState.NONE)
        assertThat(files()).containsExactlyInAnyOrder(*imagesOf(pages()))
        assertThat(dao.savedVersion("bill")).isNull()
    }
}
