package com.thekalpeshpawar.documentscanner.feature.library

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncRules
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.sync.SyncStatus
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** Shows all documents; [loadThumbnail] returns a small copy of a page. */
class LibraryViewModel(
    private val documents: DocumentRepository,
    private val settings: SettingsRepository,
    recognition: OcrRepository,
    private val sync: DriveSync,
    private val clock: Clock,
    private val timeZone: () -> TimeZone,
    private val loadThumbnail: suspend (Page) -> ImageBitmap?,
) : ViewModel() {
    private val session = MutableStateFlow(Session())

    private val sortOrder = settings.appPreferences.map { it.documentSortOrder }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<Content> =
        sortOrder.flatMapLatest { order -> documents.observeDocuments(order).map { Content(order, it) } }

    private val eventChannel = Channel<LibraryEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** The connected Drive with what the sync does now, or null. */
    private val cloud: Flow<Pair<LibraryCloud, SyncStatus>?> =
        combine(sync.account, sync.cloudEntries, sync.counts, sync.status) { account, entries, counts, status ->
            if (account == null) null
            else LibraryCloud(entries.sortedBy { it.name.value.lowercase() }, status.downloading, counts.unsynced, status.isSyncing) to status
        }

    /** The current time, once a minute. */
    private val now: Flow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.minutes)
        }
    }

    val state: StateFlow<LibraryState> = combine(content, session, recognition.unfinishedPageCount, cloud, now) { content, session, pagesToRecognize, cloud, _ ->
        toState(content, session, cloud?.second).copy(pagesToRecognize = pagesToRecognize, cloud = cloud?.first)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), LibraryState())

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.OnSortClick -> sort(action.order)
            is LibraryAction.OnToggleSelection -> session.update {
                it.copy(selected = if (action.id in it.selected) it.selected - action.id else it.selected + action.id)
            }
            LibraryAction.OnClearSelection -> session.update { it.copy(selected = emptySet()) }
            is LibraryAction.OnRenameClick -> show(LibraryDialog.Rename(action.document.id, action.document.name))
            LibraryAction.OnNameEdit -> session.update {
                if (it.dialog is LibraryDialog.Rename) it.copy(dialog = it.dialog.copy(error = null)) else it
            }
            is LibraryAction.OnNameConfirm -> rename(action.name)
            is LibraryAction.OnDeleteClick -> if (action.documents.isNotEmpty()) show(LibraryDialog.Delete(action.documents))
            LibraryAction.OnDeleteConfirm -> delete()
            LibraryAction.OnDialogDismiss -> show(null)
            is LibraryAction.OnSyncChange -> changeSync(action.documents, action.isOn)
            LibraryAction.OnSyncAllClick -> viewModelScope.launch { sync.syncAll() }
            LibraryAction.OnRefreshClick -> refresh()
            is LibraryAction.OnDownloadClick -> download(action.file)
            LibraryAction.OnMessageGone -> session.update { it.copy(message = null) }
        }
    }

    /** A small copy of [page], or null when it cannot be read. */
    suspend fun thumbnail(page: Page): ImageBitmap? = loadThumbnail(page)

    private fun show(dialog: LibraryDialog?) = session.update { it.copy(dialog = dialog) }

    private fun sort(order: DocumentSortOrder) {
        viewModelScope.launch { settings.updateAppPreferences { it.copy(documentSortOrder = order) } }
    }

    private fun rename(text: String) {
        val dialog = session.value.dialog as? LibraryDialog.Rename ?: return
        when (val name = DocumentName.create(text)) {
            is Result.Error -> show(dialog.copy(error = name.error.toUiText()))
            is Result.Success -> {
                session.update { it.copy(dialog = null, selected = emptySet()) }
                viewModelScope.launch { documents.rename(dialog.id, name.data).showFailure() }
            }
        }
    }

    private fun delete() {
        val dialog = session.value.dialog as? LibraryDialog.Delete ?: return
        session.update { it.copy(dialog = null, selected = emptySet()) }
        viewModelScope.launch { dialog.documents.forEach { sync.deleteDocument(it.id).showFailure() } }
    }

    /** Shows an error; a document that is already gone needs none. */
    private fun EmptyResult<DataError.Local>.showFailure() = onFailure { error ->
        if (error != DataError.Local.NOT_FOUND) session.update { it.copy(message = LibraryMessage(error.toUiText())) }
    }

    private fun changeSync(documents: List<LibraryDocumentUi>, isOn: Boolean) {
        session.update { it.copy(selected = emptySet()) }
        viewModelScope.launch { documents.forEach { sync.setSync(it.id, isOn) } }
    }

    private fun refresh() {
        viewModelScope.launch {
            val result = sync.refresh()
            if (result is Result.Error) session.update { it.copy(message = LibraryMessage(result.error.toUiText())) }
        }
    }

    private fun download(file: DriveFileId) {
        viewModelScope.launch {
            when (val result = sync.download(file)) {
                is Result.Success -> eventChannel.send(LibraryEvent.Downloaded(result.data))
                is Result.Error -> {
                    val retry = file.takeIf { result.error != SyncError.GONE }
                    session.update { it.copy(message = LibraryMessage(result.error.toUiText(), retry)) }
                }
            }
        }
    }

    /** What to tell about the upload of the document [id] in [state]. */
    private fun syncNote(id: DocumentId, state: SyncState, status: SyncStatus): SyncNote? = when {
        !state.isSyncOn || state is SyncState.Linked && state.pendingChange <= PendingChange.OCR_TEXT && id !in status.failed -> null
        id in status.uploading -> SyncNote.UPLOADING
        id in status.conflicts -> SyncNote.CONFLICT
        id in status.failed -> SyncNote.FAILED
        else -> SyncNote.WAITING
    }

    private fun toState(content: Content, session: Session, status: SyncStatus?): LibraryState {
        val now = clock.now()
        val zone = timeZone()
        return LibraryState(
            documents = content.documents.map { summary ->
                val document = summary.document
                LibraryDocumentUi(
                    id = document.id,
                    name = document.name.value,
                    pageCount = summary.pageCount,
                    date = DocumentDate.of(document.updatedAt, now, zone),
                    badges = SyncRules.badges(document.sync),
                    firstPage = summary.firstPage,
                    isSelected = document.id in session.selected,
                    isSyncOn = document.sync.isSyncOn,
                    isDraft = document.isDraft,
                    syncNote = status?.takeUnless { document.isDraft }?.let { syncNote(document.id, document.sync, it) },
                )
            },
            sortOrder = content.order,
            dialog = session.dialog,
            message = session.message,
        )
    }

    /** The stored documents, sorted by [order]. */
    private class Content(val order: DocumentSortOrder, val documents: List<DocumentSummary>)

    /** Parts of the state that are not stored. */
    private data class Session(
        val selected: Set<DocumentId> = emptySet(),
        val dialog: LibraryDialog? = null,
        val message: LibraryMessage? = null,
    )
}
