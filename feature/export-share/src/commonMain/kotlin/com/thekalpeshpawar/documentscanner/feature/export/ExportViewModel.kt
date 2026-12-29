package com.thekalpeshpawar.documentscanner.feature.export

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.export.DocumentExporter
import com.thekalpeshpawar.documentscanner.core.export.ExportNames
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Time without another choice after which the size is calculated. */
private val ESTIMATE_DELAY = 200.milliseconds

/** Lets the user choose what is exported and starts the export; [loadThumbnail] returns a small copy of a page. */
class ExportViewModel(
    private val savedState: SavedStateHandle,
    private val documents: DocumentRepository,
    settings: SettingsRepository,
    private val exporter: DocumentExporter,
    private val runner: ExportRunner,
    private val loadThumbnail: suspend (Page) -> ImageBitmap?,
) : ViewModel() {
    private val documentId = DocumentId(checkNotNull(savedState.get<String>(DOCUMENT_ID)))

    private val choice = MutableStateFlow(
        Choice(
            format = savedState.get<String>(FORMAT)?.let(ExportFormat::valueOf),
            selected = savedState.get<ArrayList<String>>(SELECTED_PAGES)?.mapTo(mutableSetOf(), ::PageId),
        ),
    )
    private val estimate = MutableStateFlow<Long?>(null)

    /** The document with its pages, or null while it is loading. */
    private val content = MutableStateFlow<Content?>(null)

    val state: StateFlow<ExportState> = combine(content, choice, estimate, runner.observe(documentId), ::toState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ExportState())

    private val eventChannel = Channel<ExportEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val preferred = settings.appPreferences.first().defaultExportFormat
            choice.update { it.copy(format = it.format ?: preferred) }
        }
        viewModelScope.launch {
            combine(documents.observeDocument(documentId), documents.observePages(documentId)) { document, pages -> document to pages }
                .collect { (document, pages) ->
                    if (document == null) eventChannel.send(ExportEvent.Closed) else content.value = Content(document, pages)
                }
        }
        viewModelScope.launch {
            combine(content, choice) { content, choice -> choice.pagesOf(content) to choice.format }.distinctUntilChanged()
                .collectLatest { (pages, format) ->
                    estimate.value = null
                    if (pages.isEmpty() || format == null) return@collectLatest
                    delay(ESTIMATE_DELAY)
                    estimate.value = exporter.estimateBytes(pages)
                }
        }
        viewModelScope.launch {
            runner.observe(documentId).collect { job ->
                if (job is ExportJob.ReadyToShare) {
                    runner.forget(documentId)
                    eventChannel.send(ExportEvent.Share(job.files))
                }
            }
        }
    }

    fun onAction(action: ExportAction) {
        when (action) {
            is ExportAction.OnFormatClick -> choose { it.copy(format = action.format) }
            is ExportAction.OnPagesClick -> choose { it.copy(selected = if (action.isAllPages) null else it.selected.orEmpty()) }
            is ExportAction.OnPageClick -> choose { current ->
                val selected = current.selected ?: return@choose current
                current.copy(selected = if (action.id in selected) selected - action.id else selected + action.id)
            }
            is ExportAction.OnDestinationPicked -> start(action.destination)
            ExportAction.OnShareClick -> start(null)
            ExportAction.OnCancelClick -> runner.cancel(documentId)
            ExportAction.OnMessageGone -> runner.forget(documentId)
        }
    }

    /** A small copy of [page], or null when it cannot be read. */
    suspend fun thumbnail(page: Page): ImageBitmap? = loadThumbnail(page)

    /** Stops an export that nobody would share any more. */
    override fun onCleared() {
        if (state.value.running?.isForSharing == true) runner.cancel(documentId)
    }

    private fun choose(change: (Choice) -> Choice) {
        if (state.value.running != null) return
        choice.update(change)
        savedState[FORMAT] = choice.value.format?.name
        savedState[SELECTED_PAGES] = choice.value.selected?.let { pages -> ArrayList(pages.map { it.value }) }
    }

    private fun start(destination: ExportDestination?) {
        viewModelScope.launch {
            val content = content.first { it != null } ?: return@launch
            val choice = choice.first { it.format != null }
            val pages = choice.pagesOf(content)
            if (pages.isEmpty()) {
                destination?.discard()
            } else {
                runner.forget(documentId)
                runner.start(content.document, pages, choice.format ?: ExportFormat.PDF, destination)
            }
        }
    }

    private fun toState(content: Content?, choice: Choice, estimate: Long?, job: ExportJob?): ExportState {
        if (content == null) return ExportState()
        val format = choice.format ?: ExportFormat.PDF
        val name = content.document.name.value
        val pages = choice.pagesOf(content)
        val isOneFile = format == ExportFormat.PDF || pages.size == 1
        val fileName = if (format == ExportFormat.PDF) ExportNames.pdf(name) else ExportNames.image(name, 1, 1)
        return ExportState(
            title = if (isOneFile) fileName else name,
            format = format,
            isAllPages = choice.selected == null,
            pages = content.pages.mapIndexed { index, page ->
                ExportPageUi(page, index + 1, isSelected = choice.selected == null || page.id in choice.selected)
            },
            estimatedBytes = estimate,
            saveRequest = when {
                pages.isEmpty() || choice.format == null -> null
                isOneFile -> SaveRequest.File(fileName, if (format == ExportFormat.PDF) "application/pdf" else "image/jpeg")
                else -> SaveRequest.Folder
            },
            running = job as? ExportJob.Running,
            message = when (job) {
                is ExportJob.Failed -> ExportMessage.Failed(job.error)
                is ExportJob.Saved -> ExportMessage.Saved(job.export)
                else -> null
            },
        )
    }

    private data class Content(val document: Document, val pages: List<Page>)

    private data class Choice(
        /** The chosen format, or null until the preferred one is read. */
        val format: ExportFormat?,
        /** The chosen pages, or null for all. */
        val selected: Set<PageId>?,
    ) {
        /** The pages of [content] to export, in page order. */
        fun pagesOf(content: Content?): List<Page> = content?.pages.orEmpty().filter { selected == null || it.id in selected }
    }

    private companion object {
        /** Key of the document id; also the name of the argument of [ExportRoute]. */
        const val DOCUMENT_ID = "documentId"
        const val FORMAT = "format"
        const val SELECTED_PAGES = "selectedPages"
    }
}
