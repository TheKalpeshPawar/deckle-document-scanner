package com.thekalpeshpawar.documentscanner.feature.library

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.sync.SyncStatus
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val documents = FakeDocuments("b", "c", "a")
    private val settings = FakeSettings()
    private val recognition = FakeRecognition()
    private val sync = FakeDriveSync(documents::deleteDocument)
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochSeconds(120) + dispatcher.scheduler.currentTime.let { it / 60_000 }.toInt().minutes
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** Runs [block] with a ViewModel whose state is watched. */
    private fun test(block: suspend TestScope.(LibraryViewModel) -> Unit) = runTest(dispatcher) {
        val viewModel = LibraryViewModel(documents, settings, recognition, sync, clock, { TimeZone.UTC }) { null }
        backgroundScope.launch(dispatcher) { viewModel.state.collect {} }
        block(viewModel)
    }

    private fun LibraryViewModel.act(vararg actions: LibraryAction) = actions.forEach { onAction(it) }

    private val LibraryViewModel.names get() = state.value.documents?.map { it.name }

    private fun LibraryViewModel.document(name: String) = state.value.documents!!.first { it.name == name }

    private fun toggle(id: String) = LibraryAction.OnToggleSelection(DocumentId(id))

    @Test
    fun `newest document is first until another order is chosen and stored`() = test { viewModel ->
        assertThat(viewModel.names).isNotNull().containsExactly("a", "c", "b")
        viewModel.act(LibraryAction.OnSortClick(DocumentSortOrder.NAME_ASC))
        assertThat(viewModel.names).isNotNull().containsExactly("a", "b", "c")
        assertThat(settings.appPreferences.value.documentSortOrder).isEqualTo(DocumentSortOrder.NAME_ASC)
    }

    @Test
    fun `dates move on while the screen is open`() = test { viewModel ->
        assertThat(viewModel.document("a").date).isEqualTo(DocumentDate.JustNow)
        advanceTimeBy(3.minutes + 1.minutes / 2)
        assertThat(viewModel.document("a").date).isEqualTo(DocumentDate.MinutesAgo(3))
    }

    @Test
    fun `selection ends with its last document`() = test { viewModel ->
        viewModel.act(toggle("a"), toggle("b"), toggle("a"))
        assertThat(viewModel.state.value.selected.map { it.name }).containsExactly("b")
        documents.deleteDocument(DocumentId("b"))
        assertThat(viewModel.state.value.isSelecting).isFalse()
    }

    @Test
    fun `selected documents are deleted after the question`() = test { viewModel ->
        viewModel.act(toggle("a"), toggle("b"), LibraryAction.OnDeleteClick(emptyList()))
        assertThat(viewModel.state.value.dialog).isNull()
        viewModel.act(LibraryAction.OnDeleteClick(viewModel.state.value.selected), LibraryAction.OnDialogDismiss, LibraryAction.OnDeleteConfirm)
        assertThat(viewModel.names).isNotNull().containsExactly("a", "c", "b")
        viewModel.act(LibraryAction.OnDeleteClick(viewModel.state.value.selected), LibraryAction.OnDeleteConfirm)
        assertThat(viewModel.names).isNotNull().containsExactly("c")
        assertThat(viewModel.state.value.selected).isEmpty()
    }

    @Test
    fun `one failed deletion does not stop the others`() = test { viewModel ->
        documents.errors["a"] = DataError.Local.UNKNOWN
        documents.errors["b"] = DataError.Local.NOT_FOUND
        viewModel.act(LibraryAction.OnDeleteClick(viewModel.state.value.documents!!), LibraryAction.OnDeleteConfirm)
        assertThat(viewModel.names).isNotNull().containsExactly("a", "b")
        assertThat(viewModel.state.value.message).isEqualTo(LibraryMessage(DataError.Local.UNKNOWN.toUiText()))
        viewModel.act(LibraryAction.OnMessageGone)
        assertThat(viewModel.state.value.message).isNull()
    }

    @Test
    fun `refused name keeps the dialog and a valid one is trimmed`() = test { viewModel ->
        viewModel.act(toggle("a"), LibraryAction.OnRenameClick(viewModel.document("a")), LibraryAction.OnNameConfirm("\u200B "))
        assertThat((viewModel.state.value.dialog as LibraryDialog.Rename).error).isNotNull()
        viewModel.act(LibraryAction.OnNameEdit)
        assertThat((viewModel.state.value.dialog as LibraryDialog.Rename).error).isNull()
        viewModel.act(LibraryAction.OnNameConfirm(" Rent 🏠 "))
        assertThat(viewModel.names).isNotNull().containsExactly("Rent 🏠", "c", "b")
        assertThat(viewModel.state.value.isSelecting).isFalse()
    }

    @Test
    fun `pages without text are counted`() = test { viewModel ->
        recognition.unfinishedPageCount.value = 12
        assertThat(viewModel.state.value.pagesToRecognize).isEqualTo(12)
    }

    @Test
    fun `drive is shown only while an account is connected`() = test { viewModel ->
        sync.cloudEntries.value = listOf(entry("b"), entry("A"))
        assertThat(viewModel.state.value.cloud).isNull()
        sync.signedIn()
        assertThat(viewModel.state.value.cloud!!.entries.map { it.name.value }).containsExactly("A", "b")
    }

    @Test
    fun `downloaded document is opened and a failed download can be repeated`() = test { viewModel ->
        val events = mutableListOf<LibraryEvent>()
        backgroundScope.launch(dispatcher) { viewModel.events.collect { events += it } }
        val file = DriveFileId("f")
        listOf(SyncError.NO_CONNECTION to file, SyncError.GONE to null).forEach { (error, retry) ->
            sync.downloadResult = Result.Error(error)
            viewModel.act(LibraryAction.OnDownloadClick(file))
            assertThat(viewModel.state.value.message).isEqualTo(LibraryMessage(error.toUiText(), retry))
        }
        sync.downloadResult = Result.Success(DocumentId("new"))
        viewModel.act(LibraryAction.OnDownloadClick(file))
        assertThat(events).containsExactly(LibraryEvent.Downloaded(DocumentId("new")))
    }

    @Test
    fun `upload state replaces the date only while there is something to tell`() = test { viewModel ->
        sync.signedIn()
        fun linked(change: PendingChange) = SyncState.Linked(DriveFileId("f"), DriveVersion(1), change)
        fun note(state: SyncState, status: SyncStatus = SyncStatus()): SyncNote? {
            documents.summaries.value = documents.summaries.value.map { it.copy(document = it.document.copy(sync = state)) }
            sync.status.value = status
            return viewModel.document("a").syncNote
        }
        val id = DocumentId("a")
        assertThat(note(SyncState.LocalOnly)).isNull()
        assertThat(note(SyncState.AwaitingFirstUpload)).isEqualTo(SyncNote.WAITING)
        assertThat(note(SyncState.AwaitingFirstUpload, SyncStatus(uploading = setOf(id)))).isEqualTo(SyncNote.UPLOADING)
        assertThat(note(linked(PendingChange.CONTENT), SyncStatus(failed = mapOf(id to SyncError.DAMAGED)))).isEqualTo(SyncNote.FAILED)
        assertThat(note(linked(PendingChange.NONE), SyncStatus(failed = mapOf(id to SyncError.DAMAGED)))).isEqualTo(SyncNote.FAILED)
        assertThat(note(linked(PendingChange.OCR_TEXT))).isNull()
        assertThat(note(linked(PendingChange.INFO))).isEqualTo(SyncNote.WAITING)
        assertThat(viewModel.document("a").isDraft).isEqualTo(false)
        documents.summaries.value = documents.summaries.value.map { it.copy(document = it.document.copy(draft = DraftState.EDITED)) }
        assertThat(viewModel.document("a").isDraft).isEqualTo(true)
        assertThat(viewModel.document("a").syncNote).isNull()
    }

    @Test
    fun `sync is changed for the whole selection`() = test { viewModel ->
        viewModel.act(toggle("a"), toggle("b"))
        viewModel.act(LibraryAction.OnSyncChange(viewModel.state.value.selected, isOn = true), LibraryAction.OnSyncAllClick, LibraryAction.OnRefreshClick)
        assertThat(sync.calls).containsExactly("sync a true", "sync b true", "sync all", "refresh")
        assertThat(viewModel.state.value.isSelecting).isFalse()
    }

    private fun entry(name: String) = CloudEntry(DriveFileId(name), DriveVersion(1), DocumentName.create(name).getOrNull()!!, 1)

    @Test
    fun `empty library is not a loading one`() = test { viewModel ->
        assertThat(LibraryState().documents).isNull()
        documents.summaries.value = emptyList()
        assertThat(viewModel.names).isNotNull().isEmpty()
    }
}
