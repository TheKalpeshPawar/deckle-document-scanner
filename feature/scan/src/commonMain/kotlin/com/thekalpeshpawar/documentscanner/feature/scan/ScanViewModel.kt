package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.processing.LargeDocumentMonitor
import com.thekalpeshpawar.documentscanner.core.processing.LargeDocumentWarning
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.files_skipped
import com.thekalpeshpawar.documentscanner.feature.scan.resources.import_undone_disk_full
import com.thekalpeshpawar.documentscanner.feature.scan.resources.one_file_skipped
import com.thekalpeshpawar.documentscanner.feature.scan.resources.photo_disk_full
import com.thekalpeshpawar.documentscanner.feature.scan.resources.photo_failed
import com.thekalpeshpawar.documentscanner.feature.scan.resources.processing_takes_a_while
import com.thekalpeshpawar.documentscanner.feature.scan.resources.processing_takes_minutes
import kotlin.math.roundToInt
import kotlin.time.DurationUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Collects the pages of one scan session and saves them in a new or an existing document. */
class ScanViewModel(
    private val savedState: SavedStateHandle,
    private val importer: PageImporter,
    private val documents: DocumentRepository,
    private val thumbnails: PageThumbnails,
    monitor: LargeDocumentMonitor,
) : ViewModel() {
    private val isNewDocument = savedState.get<Boolean>(IS_NEW_DOCUMENT)
        ?: (savedState.get<String>(DOCUMENT_ID) == null).also { savedState[IS_NEW_DOCUMENT] = it }

    private val session = MutableStateFlow(
        Session(
            documentId = savedState.get<String>(DOCUMENT_ID)?.let(::DocumentId),
            pages = savedState.get<ArrayList<String>>(SESSION_PAGES).orEmpty().map(::PageId),
        ),
    )

    private val eventChannel = Channel<ScanEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val stored = session.map { it.documentId }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(null to emptyList())
        else combine(documents.observeDocument(id), documents.observePages(id)) { document, pages -> document to pages }
    }

    val state: StateFlow<ScanState> = combine(session, stored) { session, (document, pages) -> session.toState(document, pages) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScanState())

    private var importJob: Job? = null

    /** Photos that are not saved yet, in the order they were taken. */
    private val photos = ArrayDeque<ImageSource>()

    /** Held while the removal of a page is saved. */
    private val saving = Mutex()

    private var isLeaving = false

    init {
        viewModelScope.launch {
            monitor.warning(state.map { it.pages.size + it.pendingNumbers.size }.distinctUntilChanged())
                .collect { warning -> session.update { it.copy(largeDocumentWarning = warning.toUiText()) } }
        }
    }

    fun onAction(action: ScanAction) {
        when (action) {
            is ScanAction.OnImagesPicked -> import(action.images)
            is ScanAction.OnPhotoTaken -> addPhoto(action.photo)
            ScanAction.OnPhotoFailed -> session.update { it.copy(message = photoFailed) }
            is ScanAction.OnRemovePageClick -> remove(action.page)
            ScanAction.OnUndoRemoveClick -> undoRemoval()
            is ScanAction.OnMessageGone -> hide(action.message)
            ScanAction.OnDoneClick -> finish()
            ScanAction.OnCloseClick -> if (session.value.isImporting && !session.value.isSavingPhotos) session.update { it.copy(isConfirmingClose = true) } else close()
            ScanAction.OnKeepImportingClick -> session.update { it.copy(isConfirmingClose = false) }
            ScanAction.OnStopImportClick -> close()
        }
    }

    /** A small copy of the page image [image], or null when it cannot be read. */
    suspend fun thumbnail(page: Page): ImageBitmap? = thumbnails.load(page)

    private fun undoRemoval() {
        if (!saving.isLocked) session.update { if (it.message is ScanMessage.PageRemoved) it.copy(message = null) else it }
    }

    private fun import(sources: List<ImageSource>) {
        if (sources.isNotEmpty() && !session.value.isImporting) startImport { run(sources, isPhoto = false) }
    }

    /** Adds [photo] after the photos that were taken before. */
    private fun addPhoto(photo: ImageSource) {
        if (isLeaving) return
        photos.addLast(photo)
        session.update { it.copy(waitingPhotos = photos.size) }
        if (!session.value.isImporting) startImport {}
    }

    /** Runs [first] and then adds all photos that are waiting. */
    private fun startImport(first: suspend () -> Unit) {
        if (isLeaving) return
        importJob = viewModelScope.launch {
            first()
            savePhotos()
        }
    }

    private suspend fun savePhotos() {
        while (photos.isNotEmpty()) run(listOf(photos.removeFirst()), isPhoto = true)
    }

    private suspend fun run(sources: List<ImageSource>, isPhoto: Boolean) {
        session.update {
            it.copy(
                isImporting = true,
                isSavingPhotos = isPhoto,
                importTotal = sources.size,
                importSkipped = 0,
                waitingPhotos = photos.size,
                pagesBeforeImport = it.pages,
            )
        }
        var before = session.value
        var result: ImportResult? = null
        try {
            saveRemoval()
            before = session.value
            result = importer.import(sources, before.documentId) { showProgress(it, before.pages) }
            if (result is ImportResult.Finished) awaitVisible(session.value.pages - before.pages.toSet())
        } finally {
            if (result !is ImportResult.Finished) changeDocument(before.documentId, before.pages)
            session.update { it.copy(isImporting = false, isSavingPhotos = false, isConfirmingClose = false) }
        }
        result.toMessage(isPhoto)?.let { message -> session.update { it.copy(message = message) } }
    }

    /** Waits until the saved [pages] are part of the state. */
    private suspend fun awaitVisible(pages: List<PageId>) {
        state.first { current -> current.pages.map { it.id }.containsAll(pages) }
    }

    private fun showProgress(progress: ImportProgress, earlierPages: List<PageId>) {
        if (progress.saved.isNotEmpty()) changeDocument(progress.documentId, earlierPages + progress.saved)
        session.update { it.copy(importSkipped = progress.skipped) }
    }

    private fun changeDocument(id: DocumentId?, pages: List<PageId>) {
        savedState[DOCUMENT_ID] = id?.value
        savedState[SESSION_PAGES] = ArrayList(pages.map { it.value })
        session.update { it.copy(documentId = id, pages = pages) }
    }

    private fun remove(page: ScanPageUi) {
        viewModelScope.launch {
            if (session.value.isImporting || (session.value.message as? ScanMessage.PageRemoved)?.id == page.id) return@launch
            saveRemoval()
            val current = session.value
            when {
                current.isImporting || isLeaving || page.id !in current.pages -> Unit
                isNewDocument && current.pages.size == 1 -> delete(page.id)
                else -> session.update { it.copy(message = ScanMessage.PageRemoved(page.id, page.number)) }
            }
        }
    }

    private fun hide(message: ScanMessage) {
        viewModelScope.launch {
            if (session.value.message != message) return@launch
            if (message is ScanMessage.PageRemoved) saveRemoval() else session.update { it.copy(message = null) }
        }
    }

    /** Hides the current message and deletes the page it offered to bring back. */
    private suspend fun saveRemoval() = saving.withLock {
        val message = session.value.message
        if (message is ScanMessage.PageRemoved) deletePage(message.id)
        session.update { if (it.message == message) it.copy(message = null) else it }
    }

    private suspend fun delete(page: PageId) = saving.withLock { deletePage(page) }

    private suspend fun deletePage(page: PageId) {
        documents.deletePage(page)
            .onSuccess {
                val remaining = session.value.pages - page
                changeDocument(session.value.documentId.takeUnless { isNewDocument && remaining.isEmpty() }, remaining)
            }
            .onFailure { error -> session.update { it.copy(message = ScanMessage.Info(error.toUiText())) } }
    }

    private fun finish() {
        if (!session.value.isImporting || session.value.isSavingPhotos) leave { session.value.documentId?.let(ScanEvent::Done) }
    }

    private fun close() = leave { ScanEvent.Closed }

    /**
     * Sends [event] after waiting photos are saved, another running import is undone and a removed page is deleted.
     * The screen stays open when there is no event.
     */
    private fun leave(event: () -> ScanEvent?) {
        if (isLeaving) return
        isLeaving = true
        viewModelScope.launch {
            if (session.value.isSavingPhotos) importJob?.join() else importJob?.cancelAndJoin()
            savePhotos()
            if (session.value.message is ScanMessage.PageRemoved) saveRemoval()
            val next = event()
            if (next == null) isLeaving = false else eventChannel.send(next)
        }
    }

    private fun Session.toState(document: Document?, stored: List<Page>): ScanState {
        val removed = (message as? ScanMessage.PageRemoved)?.id
        val visible = stored.filter { it.id != removed }
        val added = pages.toSet()
        val shown = visible.mapIndexedNotNull { index, page ->
            if (page.id in added) ScanPageUi(page, index + 1) else null
        }
        val importing = if (isImporting) importTotal - importSkipped - shown.count { it.id !in pagesBeforeImport } else 0
        return ScanState(
            documentName = document?.name?.value?.takeUnless { isNewDocument },
            pages = shown,
            pendingNumbers = List(importing.coerceAtLeast(0) + waitingPhotos) { visible.size + it + 1 },
            isImporting = isImporting,
            isSavingPhotos = isSavingPhotos,
            isConfirmingClose = isConfirmingClose,
            largeDocumentWarning = largeDocumentWarning,
            message = message,
        )
    }

    /** Parts of the state that are not in the database. */
    private data class Session(
        /** The document that receives pages, or null before its first page. */
        val documentId: DocumentId?,
        /** Pages added in this session. */
        val pages: List<PageId>,
        val isImporting: Boolean = false,
        /** True when the running import adds a photo of the camera. */
        val isSavingPhotos: Boolean = false,
        /** Number of photos that wait for the running import. */
        val waitingPhotos: Int = 0,
        /** Number of images in the running import. */
        val importTotal: Int = 0,
        /** Images of the running import that were skipped. */
        val importSkipped: Int = 0,
        /** Pages of the session when the running import started. */
        val pagesBeforeImport: List<PageId> = emptyList(),
        val isConfirmingClose: Boolean = false,
        val largeDocumentWarning: UiText? = null,
        val message: ScanMessage? = null,
    )

    private companion object {
        /** Key of the document id; also the name of the argument of [ScanRoute]. */
        const val DOCUMENT_ID = "documentId"
        const val IS_NEW_DOCUMENT = "isNewDocument"
        const val SESSION_PAGES = "sessionPages"
    }
}

private val photoFailed = ScanMessage.Info(UiText.Resource(Res.string.photo_failed))

private fun ImportResult.toMessage(isPhoto: Boolean): ScanMessage? = when (this) {
    is ImportResult.Finished -> when {
        skipped == 0 -> null
        isPhoto -> photoFailed
        skipped == 1 -> ScanMessage.Info(UiText.Resource(Res.string.one_file_skipped))
        else -> ScanMessage.Info(UiText.Resource(Res.string.files_skipped, listOf(skipped)))
    }
    is ImportResult.Undone -> ScanMessage.Info(
        when {
            error != DataError.Local.DISK_FULL -> error.toUiText()
            isPhoto -> UiText.Resource(Res.string.photo_disk_full)
            else -> UiText.Resource(Res.string.import_undone_disk_full)
        },
    )
}

private fun LargeDocumentWarning.toUiText(): UiText = when (val time = time) {
    null -> UiText.Resource(Res.string.processing_takes_a_while)
    else -> UiText.Resource(Res.string.processing_takes_minutes, listOf(time.toDouble(DurationUnit.MINUTES).roundToInt().coerceAtLeast(1)))
}
