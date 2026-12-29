package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.sync.SyncStatus
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    private var documents = FakeDocuments("a", "b", "c")
    private val previews = FakePreviews()
    private val sync = FakeDriveSync { documents.deleteDocument(it) }
    private val handle = SavedStateHandle(mapOf("documentId" to "bill"))
    private val clock = object : Clock {
        override fun now(): Instant = start
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = EditorViewModel(handle, documents, previews, clock, sync)

    private fun EditorViewModel.act(vararg actions: EditorAction) = actions.forEach { onAction(it) }

    private val EditorViewModel.shown get() = state.value.pages.map { it.id.value }

    private val EditorViewModel.current get() = state.value.current?.id?.value

    private fun show(id: String) = EditorAction.OnPageShown(PageId(id))

    private fun delete(id: String) = EditorAction.OnDeletePageClick(PageId(id))

    private fun move(id: String, to: Int) = EditorAction.OnMovePage(PageId(id), to)

    private fun EditorViewModel.undo() = act(EditorAction.OnUndoClick(state.value.message!!))

    private fun TestScope.eventsOf(viewModel: EditorViewModel): List<EditorEvent> {
        val events = mutableListOf<EditorEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `opens at the first page and later at the page shown last`() {
        val viewModel = viewModel()
        assertThat(viewModel.current).isEqualTo("a")
        assertThat(viewModel.state.value.name).isEqualTo("Bill")
        viewModel.act(show("c"))
        assertThat(viewModel().current).isEqualTo("c")
    }

    @Test
    fun `opens at the requested page unless it is gone`() {
        listOf("c" to "c", "gone" to "a").forEach { (requested, shown) ->
            handle["pageId"] = requested
            handle.remove<String>("currentPage")
            assertThat(viewModel().current).isEqualTo(shown)
        }
        handle["currentPage"] = "b"
        assertThat(viewModel().current).isEqualTo("b")
    }

    @Test
    fun `quick turns and flips add up on the shown page only`() {
        documents.gate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.act(show("b"), EditorAction.OnRotateClick(true), EditorAction.OnRotateClick(true), EditorAction.OnFlipClick(false))
        viewModel.act(show("c"))
        documents.gate.complete(Unit)
        val (a, b, c) = documents.pages.value.map { it.transform }
        assertThat(b.rotation).isEqualTo(Rotation.HALF_TURN)
        assertThat(b.flipHorizontal to b.flipVertical).isEqualTo(false to true)
        assertThat(a).isEqualTo(c)
        viewModel.act(show("b"), EditorAction.OnFlipClick(true), EditorAction.OnFlipClick(false))
        assertThat(documents.pages.value[1].transform.let { it.flipHorizontal to it.flipVertical }).isEqualTo(true to false)
    }

    @Test
    fun `only a failed page is recognised again`() {
        documents.pages.value = documents.pages.value.mapIndexed { index, page -> page.copy(ocr = if (index == 0) OcrState.Failed else OcrState.Done("x")) }
        val viewModel = viewModel()
        viewModel.act(EditorAction.OnRecognizeAgainClick, show("b"), EditorAction.OnRecognizeAgainClick)
        assertThat(documents.pages.value.take(2).map { it.ocr }).containsExactly(OcrState.Pending, OcrState.Done("x"))
    }

    @Test
    fun `deleted page is hidden at once and stored until the message is gone`() {
        val viewModel = viewModel()
        viewModel.act(show("b"), delete("b"))
        assertThat(viewModel.shown).containsExactly("a", "c")
        assertThat(viewModel.state.value.pages.map { it.number }).containsExactly(1, 2)
        assertThat(viewModel.current).isEqualTo("c")
        assertThat(documents.ids).containsExactly("a", "b", "c")
        viewModel.act(EditorAction.OnMessageGone(viewModel.state.value.message!!))
        assertThat(documents.ids).containsExactly("a", "c")
        assertThat(viewModel.state.value.message).isNull()
    }

    @Test
    fun `undo brings a deleted page back and shows it`() {
        val viewModel = viewModel()
        viewModel.act(show("c"), delete("c"))
        assertThat(viewModel.current).isEqualTo("b")
        viewModel.undo()
        assertThat(viewModel.shown).containsExactly("a", "b", "c")
        assertThat(viewModel.current).isEqualTo("c")
    }

    @Test
    fun `late undo of an earlier deletion changes nothing`() {
        val viewModel = viewModel()
        viewModel.act(delete("a"))
        val first = viewModel.state.value.message!!
        viewModel.act(delete("b"), EditorAction.OnUndoClick(first), EditorAction.OnMessageGone(first))
        assertThat(documents.ids).containsExactly("b", "c")
        assertThat(viewModel.shown).containsExactly("c")
        assertThat(viewModel.state.value.message).isEqualTo(EditorMessage.PageDeleted(PageId("b"), 1))
    }

    @Test
    fun `deleting the same page twice asks for nothing`() {
        documents = FakeDocuments("a", "b")
        val viewModel = viewModel()
        viewModel.act(delete("a"), delete("a"))
        assertThat(viewModel.shown).containsExactly("b")
        assertThat(viewModel.state.value.dialog).isNull()
    }

    @Test
    fun `page that could not be deleted returns with an error`() {
        val viewModel = viewModel()
        viewModel.act(delete("a"))
        documents.error = DataError.Local.UNKNOWN
        viewModel.act(EditorAction.OnMessageGone(viewModel.state.value.message!!))
        assertThat(viewModel.shown).containsExactly("a", "b", "c")
        assertThat(viewModel.state.value.message).isEqualTo(EditorMessage.Info(DataError.Local.UNKNOWN.toUiText()))
    }

    @Test
    fun `only page is deleted with its document after a question`() = runTest {
        documents = FakeDocuments("a", "b")
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(delete("a"), delete("b"))
        assertThat(viewModel.state.value.dialog).isEqualTo(EditorDialog.DeleteOnlyPage)
        viewModel.act(EditorAction.OnDialogDismiss)
        assertThat(documents.ids).containsExactly("b")
        viewModel.act(delete("b"), EditorAction.OnDeleteDocumentConfirm)
        assertThat(documents.document.value).isNull()
        assertThat(events).containsExactly(EditorEvent.Closed)
    }

    @Test
    fun `move is shown before it is saved and keeps the shown page`() {
        val viewModel = viewModel()
        documents.gate = CompletableDeferred()
        viewModel.act(show("a"), move("a", 2), move("b", 1))
        assertThat(viewModel.shown).containsExactly("c", "b", "a")
        assertThat(viewModel.current).isEqualTo("a")
        assertThat(documents.ids).containsExactly("a", "b", "c")
        documents.gate.complete(Unit)
        assertThat(documents.ids).containsExactly("c", "b", "a")
        documents.pages.value = documents.pages.value.reversed()
        assertThat(viewModel.shown).containsExactly("a", "b", "c")
    }

    @Test
    fun `move after a deletion uses the positions the user sees`() {
        documents = FakeDocuments("a", "b", "c", "d")
        val viewModel = viewModel()
        viewModel.act(delete("a"), move("d", 0))
        assertThat(viewModel.shown).containsExactly("d", "b", "c")
        assertThat(documents.ids).containsExactly("d", "b", "c")
    }

    @Test
    fun `failed move returns to the stored order`() {
        val viewModel = viewModel()
        documents.error = DataError.Local.DISK_FULL
        viewModel.act(move("a", 2))
        assertThat(viewModel.shown).containsExactly("a", "b", "c")
        assertThat(viewModel.state.value.message).isNotNull().isInstanceOf<EditorMessage.Info>()
    }

    @Test
    fun `moves outside the document are ignored`() {
        val viewModel = viewModel()
        viewModel.act(move("a", -1), move("c", 3), move("x", 0), move("b", 1))
        assertThat(documents.ids).containsExactly("a", "b", "c")
        assertThat(viewModel.state.value.message).isNull()
    }

    @Test
    fun `filter for all pages is undone to the filter each page had`() {
        val viewModel = viewModel()
        viewModel.act(show("a"), EditorAction.OnFilterClick(PageFilter.SHARPEN), show("b"), EditorAction.OnFilterClick(PageFilter.GRAYSCALE))
        viewModel.act(EditorAction.OnApplyToAllClick)
        assertThat(documents.pages.value.map { it.transform.filter }.distinct()).containsExactly(PageFilter.GRAYSCALE)
        assertThat((viewModel.state.value.message as EditorMessage.FilterApplied).pageCount).isEqualTo(3)
        viewModel.act(show("c"), EditorAction.OnFilterClick(PageFilter.AUTO_ENHANCE))
        viewModel.undo()
        assertThat(documents.pages.value.map { it.transform.filter })
            .containsExactly(PageFilter.SHARPEN, PageFilter.GRAYSCALE, PageFilter.AUTO_ENHANCE)
    }

    @Test
    fun `filter for all pages leaves out a deleted page`() {
        val viewModel = viewModel()
        viewModel.act(delete("c"), EditorAction.OnApplyToAllClick)
        assertThat((viewModel.state.value.message as EditorMessage.FilterApplied).pageCount).isEqualTo(2)
        assertThat(documents.ids).containsExactly("a", "b")
    }

    @Test
    fun `failed edit shows an error and no undo`() {
        val viewModel = viewModel()
        documents.error = DataError.Local.DISK_FULL
        viewModel.act(EditorAction.OnApplyToAllClick)
        assertThat(viewModel.state.value.message).isEqualTo(EditorMessage.Info(DataError.Local.DISK_FULL.toUiText()))
    }

    @Test
    fun `first added page is shown, and nothing changes when none is added`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(show("b"), delete("a"), EditorAction.OnAddPagesClick)
        assertThat(events).containsExactly(EditorEvent.OpenScan(billId))
        assertThat(documents.ids).containsExactly("b", "c")
        assertThat(viewModel.current).isEqualTo("b")
        documents.appendPages(billId, listOf(pageOf("d")))
        documents.appendPages(billId, listOf(pageOf("e")))
        assertThat(viewModel.current).isEqualTo("d")
        viewModel.act(show("a"), show("b"))
        documents.appendPages(billId, listOf(pageOf("f")))
        assertThat(viewModel.current).isEqualTo("b")
    }

    @Test
    fun `crop opens with the visible page number`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(show("c"), delete("a"), EditorAction.OnCropClick)
        assertThat(events).containsExactly(EditorEvent.OpenCrop(PageId("c"), 2))
    }

    @Test
    fun `invalid name keeps the dialog open and a valid one is saved`() {
        val viewModel = viewModel()
        viewModel.act(EditorAction.OnNameClick, EditorAction.OnNameConfirm("  "))
        assertThat((viewModel.state.value.dialog as EditorDialog.Rename).error).isNotNull()
        viewModel.act(EditorAction.OnNameEdit)
        assertThat(viewModel.state.value.dialog).isEqualTo(EditorDialog.Rename())
        viewModel.act(EditorAction.OnNameConfirm(" बिल 👨‍👩‍👧 "))
        assertThat(viewModel.state.value.name).isEqualTo("बिल 👨‍👩‍👧")
        assertThat(viewModel.state.value.dialog).isNull()
    }

    @Test
    fun `sync state follows the account and the document`() {
        val viewModel = viewModel()
        assertThat(viewModel.state.value.sync).isNull()
        sync.signedIn()
        assertThat(viewModel.state.value.sync).isEqualTo(EditorSync.OFF)
        viewModel.act(EditorAction.OnSyncClick)
        val linked = SyncState.Linked(DriveFileId("f"), DriveVersion(1), PendingChange.NONE)
        listOf(
            SyncState.AwaitingFirstUpload to EditorSync.WAITING,
            linked.copy(pendingChange = PendingChange.CONTENT) to EditorSync.WAITING,
            linked to EditorSync.UP_TO_DATE,
        ).forEach { (state, shown) ->
            documents.document.value = documents.document.value?.copy(sync = state)
            assertThat(viewModel.state.value.sync).isEqualTo(shown)
        }
        sync.status.value = SyncStatus(uploading = setOf(billId))
        assertThat(viewModel.state.value.sync).isEqualTo(EditorSync.UPLOADING)
        sync.status.value = SyncStatus(failed = mapOf(billId to SyncError.DAMAGED))
        assertThat(viewModel.state.value.sync).isEqualTo(EditorSync.FAILED)
        viewModel.act(EditorAction.OnSyncClick)
        assertThat(sync.calls).containsExactly("sync bill true", "sync bill false")
    }

    @Test
    fun `closing twice saves the deletion and closes once`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(delete("b"), EditorAction.OnCloseClick, EditorAction.OnCloseClick)
        assertThat(events).containsExactly(EditorEvent.Closed)
        assertThat(documents.ids).containsExactly("a", "c")
    }

    @Test
    fun `done finishes the draft after the deletion is saved, and back keeps it`() = runTest {
        documents.document.value = documents.document.value?.copy(draft = DraftState.EDITED)
        val left = viewModel()
        left.act(EditorAction.OnCloseClick)
        assertThat(documents.document.value?.isDraft).isEqualTo(true)
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        assertThat(viewModel.state.value.draft).isEqualTo(DraftState.EDITED)
        viewModel.act(delete("b"), EditorAction.OnDoneClick, EditorAction.OnDoneClick)
        assertThat(documents.ids).containsExactly("a", "c")
        assertThat(documents.document.value?.isDraft).isEqualTo(false)
        assertThat(events).containsExactly(EditorEvent.Closed)
    }

    @Test
    fun `discarding keeps an edited document open with the page that was deleted last`() = runTest {
        documents.document.value = documents.document.value?.copy(draft = DraftState.EDITED)
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(delete("b"), EditorAction.OnDiscardClick)
        assertThat(viewModel.state.value.dialog).isEqualTo(EditorDialog.Discard)
        assertThat(viewModel.state.value.draft).isEqualTo(DraftState.EDITED)
        viewModel.act(EditorAction.OnDiscardConfirm)
        assertThat(viewModel.state.value.dialog).isNull()
        assertThat(viewModel.state.value.draft).isEqualTo(DraftState.NONE)
        assertThat(viewModel.shown).containsExactly("a", "b", "c")
        assertThat(events).isEmpty()
    }

    @Test
    fun `discarding a new document closes the editor`() = runTest {
        documents.document.value = documents.document.value?.copy(draft = DraftState.NEW)
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(EditorAction.OnDiscardClick, EditorAction.OnDiscardConfirm)
        assertThat(events).containsExactly(EditorEvent.Closed)
    }

    @Test
    fun `draft that could not be finished stays open`() = runTest {
        documents.document.value = documents.document.value?.copy(draft = DraftState.EDITED)
        documents.error = DataError.Local.DISK_FULL
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(delete("b"), EditorAction.OnDoneClick)
        assertThat(events).isEmpty()
        assertThat(viewModel.state.value.draft).isEqualTo(DraftState.EDITED)
        assertThat(viewModel.state.value.message).isNotNull()
    }

    @Test
    fun `document that does not exist closes the editor`() = runTest {
        documents.document.value = null
        val viewModel = viewModel()
        assertThat(eventsOf(viewModel)).containsExactly(EditorEvent.Closed)
        assertThat(viewModel.shown).isEmpty()
    }

    @Test
    fun `page removed elsewhere is followed by its neighbour`() {
        val viewModel = viewModel()
        viewModel.act(show("b"))
        documents.pages.value = documents.pages.value.filter { it.id.value != "b" }
        assertThat(viewModel.current).isEqualTo("c")
    }

    @Test
    fun `images are missing only when none can be read`() {
        val viewModel = viewModel()
        viewModel.act(EditorAction.OnPageUnreadable)
        assertThat(viewModel.state.value.isMissing).isFalse()
        previews.isReadable = false
        viewModel.act(EditorAction.OnPageUnreadable)
        assertThat(viewModel.state.value.isMissing).isTrue()
    }
}
