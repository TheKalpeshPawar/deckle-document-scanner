package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncRules
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncStatus
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shows the pages of one document and saves every edit at once; a deleted page is kept until its undo has passed. */
class EditorViewModel(
    private val savedState: SavedStateHandle,
    private val documents: DocumentRepository,
    private val previews: EditorPreviews,
    private val clock: Clock,
    private val driveSync: DriveSync,
) : ViewModel() {
    private val documentId = DocumentId(checkNotNull(savedState.get<String>(DOCUMENT_ID)))

    private val session = MutableStateFlow(Session(currentId = (savedState.get<String>(CURRENT_PAGE) ?: savedState.get<String>(OPENED_PAGE))?.let(::PageId)))

    val state: StateFlow<EditorState> =
        combine(session, driveSync.account, driveSync.status) { session, account, status ->
            session.toState().copy(sync = if (account == null) null else session.document?.syncIn(status))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, EditorState())

    private val eventChannel = Channel<EditorEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** Held while an edit is saved, so that edits are saved in the order they are made. */
    private val saving = Mutex()

    private var isLeaving = false

    init {
        viewModelScope.launch {
            combine(documents.observeDocument(documentId), documents.observePages(documentId)) { document, pages -> document to pages }
                .collect { (document, pages) -> if (document == null) close() else show(document, pages) }
        }
    }

    fun onAction(action: EditorAction) {
        when (action) {
            is EditorAction.OnPageShown -> select(action.id)
            is EditorAction.OnRotateClick -> edit { turned(action.clockwise, it) }
            is EditorAction.OnFlipClick -> edit { flipped(action.horizontal, it) }
            EditorAction.OnFilterToolClick -> session.update { it.copy(isFilterOpen = !it.isFilterOpen) }
            is EditorAction.OnFilterClick -> edit { withFilter(action.filter, it) }
            EditorAction.OnApplyToAllClick -> applyFilterToAll()
            is EditorAction.OnMovePage -> move(action.id, action.to)
            is EditorAction.OnDeletePageClick -> deletePage(action.id)
            is EditorAction.OnUndoClick -> undo(action.message)
            is EditorAction.OnMessageGone -> save { if (session.value.message == action.message) replaceMessage(null) }
            EditorAction.OnNameClick -> show(EditorDialog.Rename())
            EditorAction.OnNameEdit -> session.update { if (it.dialog is EditorDialog.Rename) it.copy(dialog = EditorDialog.Rename()) else it }
            is EditorAction.OnNameConfirm -> rename(action.name)
            EditorAction.OnSyncClick -> save { driveSync.setSync(documentId, isOn = session.value.document?.sync?.isSyncOn == false) }
            EditorAction.OnDeleteDocumentClick -> show(EditorDialog.DeleteDocument)
            EditorAction.OnDeleteDocumentConfirm -> deleteDocument()
            EditorAction.OnDialogDismiss -> show(null)
            EditorAction.OnPageUnreadable -> checkImages()
            EditorAction.OnRecognizeAgainClick -> edit { if (ocr == OcrState.Failed) withOcr(OcrState.Pending, it) else this }
            EditorAction.OnCropClick -> state.value.current?.let { navigate(EditorEvent.OpenCrop(it.id, it.number)) }
            EditorAction.OnAddPagesClick -> addPages()
            EditorAction.OnExportClick -> navigate(EditorEvent.OpenExport(documentId))
            EditorAction.OnDiscardClick -> show(EditorDialog.Discard)
            EditorAction.OnDiscardConfirm -> discardDraft()
            EditorAction.OnDoneClick -> finishDraft()
            EditorAction.OnCloseClick -> close()
        }
    }

    /** The finished [page] with its longer edge at most [maxEdge] pixels, or null when it cannot be read. */
    suspend fun preview(page: Page, maxEdge: Int): ImageBitmap? = previews.load(page, maxEdge)

    private fun show(document: Document, pages: List<Page>) {
        session.update { before ->
            val ids = pages.map { it.id }
            val after = before.copy(document = document, pages = pages, order = before.order.takeUnless { it == ids }, isMissing = false)
            val added = before.pagesBeforeAdding?.let { known -> ids.firstOrNull { it !in known } }
            val visible = after.visible().map { it.id }
            when {
                added != null -> after.copy(currentId = added)
                before.currentId in visible -> after
                else -> after.copy(currentId = visible.getOrNull(before.currentIndex().coerceAtMost(visible.lastIndex)))
            }
        }
        savedState[CURRENT_PAGE] = session.value.currentId?.value
    }

    private fun show(dialog: EditorDialog?) = session.update { it.copy(dialog = dialog) }

    private fun select(id: PageId?) {
        savedState[CURRENT_PAGE] = id?.value
        session.update { it.copy(currentId = id, pagesBeforeAdding = null) }
    }

    /** Runs [block] after all earlier edits are saved. */
    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch { saving.withLock { block() } }
    }

    /** Saves the result of [change] on the shown page. */
    private fun edit(change: Page.(Instant) -> Page) {
        val id = state.value.current?.id ?: return
        save { documents.updatePage(id) { it.change(clock.now()) }.showFailure() }
    }

    private fun applyFilterToAll() {
        val id = state.value.current?.id ?: return
        save {
            replaceMessage(null)
            val filter = when (val page = documents.page(id)) {
                is Result.Error -> return@save page.showFailure()
                is Result.Success -> page.data.transform.filter
            }
            val previous = mutableMapOf<PageId, PageFilter>()
            var count = 0
            documents.updatePages(documentId) { page ->
                count++
                if (page.transform.filter != filter) previous[page.id] = page.transform.filter
                page.withFilter(filter, clock.now())
            }
                .onSuccess { replaceMessage(EditorMessage.FilterApplied(filter, count, previous)) }
                .showFailure()
        }
    }

    private fun move(id: PageId, to: Int) {
        val visible = session.value.visible().map { it.id }
        val from = visible.indexOf(id)
        if (from < 0 || to !in visible.indices || from == to) return
        val order = visible.moved(from, to)
        session.update { it.copy(order = order) }
        save {
            replaceMessage(null)
            val stored = documents.observePages(documentId).first().map { it.id }
            val result = documents.movePage(documentId, stored.indexOf(id), to)
            if (result is Result.Error) session.update { it.copy(order = null) }
            result.showFailure()
        }
    }

    private fun deletePage(id: PageId) = save {
        if ((session.value.message as? EditorMessage.PageDeleted)?.id == id) return@save
        replaceMessage(null)
        val visible = session.value.visible().map { it.id }
        val index = visible.indexOf(id)
        when {
            index < 0 -> Unit
            visible.size == 1 -> show(EditorDialog.DeleteOnlyPage)
            else -> {
                val next = visible.getOrNull(index + 1) ?: visible[index - 1]
                if (session.value.currentId == id) select(next)
                session.update { it.copy(message = EditorMessage.PageDeleted(id, index + 1)) }
            }
        }
    }

    private fun undo(message: EditorMessage) = save {
        if (session.value.message != message) return@save
        session.update { it.copy(message = null) }
        when (message) {
            is EditorMessage.Info -> Unit
            is EditorMessage.PageDeleted -> select(message.id)
            is EditorMessage.FilterApplied -> documents.updatePages(documentId) { page ->
                val previous = message.previous[page.id]
                if (previous == null || page.transform.filter != message.filter) page else page.withFilter(previous, clock.now())
            }.showFailure()
        }
    }

    /** Shows [message] and deletes the page that the message before offered to bring back. */
    private suspend fun replaceMessage(message: EditorMessage?) {
        val before = session.value.message
        if (before !is EditorMessage.PageDeleted) {
            session.update { it.copy(message = message) }
            return
        }
        documents.deletePage(before.id)
            .onSuccess {
                session.update { current ->
                    current.copy(pages = current.pages.filter { it.id != before.id }, message = message)
                }
            }
            .onFailure { error -> session.update { it.copy(message = EditorMessage.Info(error.toUiText())) } }
    }

    private suspend fun EmptyResult<DataError.Local>.showFailure() {
        if (this is Result.Error) replaceMessage(EditorMessage.Info(error.toUiText()))
    }

    private fun rename(text: String) {
        when (val name = DocumentName.create(text)) {
            is Result.Error -> show(EditorDialog.Rename(name.error.toUiText()))
            is Result.Success -> {
                show(null)
                save { documents.rename(documentId, name.data).showFailure() }
            }
        }
    }

    private fun deleteDocument() {
        show(null)
        save { driveSync.deleteDocument(documentId).onSuccess { finish() }.showFailure() }
    }

    private fun checkImages() {
        viewModelScope.launch {
            val pages = session.value.visible()
            if (pages.isNotEmpty() && !previews.isAnyReadable(pages)) session.update { it.copy(isMissing = true) }
        }
    }

    private fun addPages() {
        session.update { current -> current.copy(pagesBeforeAdding = current.pages.mapTo(mutableSetOf()) { it.id }) }
        navigate(EditorEvent.OpenScan(documentId))
    }

    /** Sends [event] after the edits are saved and a deleted page is gone. */
    private fun navigate(event: EditorEvent) = save {
        replaceMessage(null)
        eventChannel.send(event)
    }

    private fun close() = save {
        if (isLeaving) return@save
        replaceMessage(null)
        finish()
    }

    /** Brings the last finished version back; the editor closes by itself when the document was new. */
    private fun discardDraft() {
        show(null)
        save {
            session.update { it.copy(message = null) }
            documents.discardDraft(documentId).showFailure()
        }
    }

    private fun finishDraft() = save {
        if (isLeaving) return@save
        replaceMessage(null)
        if (session.value.message != null) return@save
        documents.finishDraft(documentId).onSuccess { finish() }.showFailure()
    }

    private suspend fun finish() {
        isLeaving = true
        eventChannel.send(EditorEvent.Closed)
    }

    /** Everything the state is made from. */
    private data class Session(
        val document: Document? = null,
        /** The stored pages, a deleted page that can still be brought back included. */
        val pages: List<Page> = emptyList(),
        /** Order of the visible pages until a move is saved, or null. */
        val order: List<PageId>? = null,
        val currentId: PageId? = null,
        /** Pages that existed when the user went to add more, or null. */
        val pagesBeforeAdding: Set<PageId>? = null,
        val isFilterOpen: Boolean = false,
        val isMissing: Boolean = false,
        val dialog: EditorDialog? = null,
        val message: EditorMessage? = null,
    ) {
        fun visible(): List<Page> {
            val removed = (message as? EditorMessage.PageDeleted)?.id
            val remaining = pages.filter { it.id != removed }
            val byId = remaining.associateBy { it.id }
            return if (order != null && byId.keys == order.toSet()) order.map(byId::getValue) else remaining
        }

        fun currentIndex(): Int = visible().indexOfFirst { it.id == currentId }.coerceAtLeast(0)

        fun toState() = EditorState(
            name = document?.name?.value.orEmpty(),
            badges = document?.let { SyncRules.badges(it.sync) }.orEmpty(),
            draft = document?.draft ?: DraftState.NONE,
            pages = visible().mapIndexed { index, page -> EditorPageUi(page, index + 1) },
            currentIndex = currentIndex(),
            isFilterOpen = isFilterOpen,
            isMissing = isMissing,
            dialog = dialog,
            message = message,
        )
    }

    private companion object {
        /** Key of the document id; also the name of the argument of [EditorRoute]. */
        const val DOCUMENT_ID = "documentId"
        const val CURRENT_PAGE = "currentPage"

        /** Name of the argument of [EditorRoute] with the page to open. */
        const val OPENED_PAGE = "pageId"
    }
}

/** State of the copy of this document on Drive, given what the sync does now. */
private fun Document.syncIn(status: SyncStatus): EditorSync {
    val state = sync
    return when {
        !state.isSyncOn -> EditorSync.OFF
        id in status.uploading -> EditorSync.UPLOADING
        id in status.failed -> EditorSync.FAILED
        state is SyncState.Linked && state.pendingChange == PendingChange.NONE -> EditorSync.UP_TO_DATE
        else -> EditorSync.WAITING
    }
}

/** This list with the item at [from] moved to [to]. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

private fun Page.flipped(horizontal: Boolean, now: Instant): Page =
    withFlip(transform.flipHorizontal != horizontal, transform.flipVertical == horizontal, now)
