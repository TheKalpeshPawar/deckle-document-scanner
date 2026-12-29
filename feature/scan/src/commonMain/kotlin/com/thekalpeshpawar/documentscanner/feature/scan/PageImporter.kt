package com.thekalpeshpawar.documentscanner.feature.scan

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.common.asEmptyResult
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import okio.ForwardingSource
import okio.Source

/** Files that are copied at once. */
private const val PARALLEL_READS = 2

/** Longest edge in pixels of the copy that checks whether an image can be read. */
private const val CHECK_MAX_EDGE = 64

/** Largest copy that is decoded for edge detection. */
private val detectionLoad = ImageLoad(width = 2048, height = 1536)

/** State of an import after one of its images is finished. */
data class ImportProgress(
    /** The document that receives the pages. */
    val documentId: DocumentId,
    /** Number of images in the import. */
    val total: Int,
    /** Pages saved so far, in order. */
    val saved: List<PageId> = emptyList(),
    /** Number of images that could not become a page. */
    val skipped: Int = 0,
)

/** How an import ended. */
sealed interface ImportResult {
    /** Every image was handled; [skipped] of them are not supported or damaged. */
    data class Finished(val skipped: Int) : ImportResult

    /** The import stopped because of [error], and none of its pages were kept. */
    data class Undone(val error: DataError.Local) : ImportResult
}

/** Turns picked images into pages with detected corners. */
class PageImporter(
    private val images: PageImageStore,
    private val detector: QuadDetector,
    private val scheduler: PageScheduler,
    private val settings: SettingsRepository,
    private val documents: DocumentRepository,
    private val clock: Clock,
    private val timeZone: () -> TimeZone,
) {
    private val logger = appLogger("Import")

    /**
     * Adds a page for each of [sources], in order, to the document [target], or to a new document when it is null.
     * [onProgress] is called after each image. Cancelling removes the pages of this import.
     */
    suspend fun import(
        sources: List<ImageSource>,
        target: DocumentId?,
        onProgress: (ImportProgress) -> Unit,
    ): ImportResult {
        val unsaved = MutableStateFlow(emptySet<ImageRef>())
        var progress = ImportProgress(target ?: DocumentId.random(), sources.size)
        var result: ImportResult? = null
        try {
            result = coroutineScope {
                val reading = Semaphore(PARALLEL_READS)
                val pages = sources.map { source -> async { prepare(source, progress.documentId, reading, unsaved) } }
                pages.forEach { prepared ->
                    val outcome = prepared.await()
                    val page = (outcome as? Result.Success)?.data
                    val saved = if (page == null) outcome.asEmptyResult() else withContext(NonCancellable) {
                        save(page, isNewDocument = target == null && progress.saved.isEmpty()).onSuccess {
                            unsaved.update { it - page.original }
                            progress = progress.copy(saved = progress.saved + page.id)
                        }
                    }
                    if (saved is Result.Error) {
                        coroutineContext.cancelChildren()
                        return@coroutineScope ImportResult.Undone(saved.error)
                    }
                    if (page == null) progress = progress.copy(skipped = progress.skipped + 1)
                    onProgress(progress)
                }
                ImportResult.Finished(progress.skipped)
            }
        } finally {
            withContext(NonCancellable) {
                deleteFiles(unsaved.value)
                if (result !is ImportResult.Finished) deletePages(progress.saved)
            }
        }
        return result
    }

    /** Stores the image of [source] and finds its corners. The page is null when the image cannot be used. */
    private suspend fun prepare(
        source: ImageSource,
        documentId: DocumentId,
        reading: Semaphore,
        unsaved: MutableStateFlow<Set<ImageRef>>,
    ): Result<Page?, DataError.Local> {
        val id = PageId.random()
        val original = reading.withPermit {
            val content = source.open() ?: return Result.Success(null)
            val job = currentCoroutineContext().job
            withContext(NonCancellable) {
                images.saveOriginal(id, CancellableSource(content, job)).onSuccess { image -> unsaved.update { it + image } }
            }
        }
        return when (original) {
            is Result.Error -> if (original.error == DataError.Local.UNSUPPORTED_FORMAT) Result.Success(null) else original
            is Result.Success -> Result.Success(
                findCorners(original.data).getOrNull()?.let { corners ->
                    val now = clock.now()
                    Page.captured(id, documentId, index = 0, original.data, corners, now)
                        .withFilter(settings.appPreferences.first().defaultFilter, now)
                },
            )
        }
    }

    /** The detected corners of [image], or the full frame while detection is turned off. */
    private suspend fun findCorners(image: ImageRef): Result<CropQuad, DataError.Local> {
        val detected = scheduler.run<CropQuad, Error>(WorkKind.DETECTION, detectionLoad) {
            if (settings.appPreferences.first().detectsEdges) detector.detect(image) else Result.Error(DetectionOff)
        }
        return when (detected) {
            is Result.Success -> detected
            is Result.Error -> when (val error = detected.error) {
                is DataError.Local -> Result.Error(error)
                else -> scheduler.run(WorkKind.PREVIEW, detectionLoad) { images.load(image, CHECK_MAX_EDGE) }.map { CropQuad.FULL }
            }
        }
    }

    private suspend fun save(page: Page, isNewDocument: Boolean): EmptyResult<DataError.Local> {
        if (!isNewDocument) return documents.appendPages(page.documentId, listOf(page))
        val now = clock.now()
        val name = DocumentName.default(now.toLocalDateTime(timeZone()))
        return documents.createDocument(Document(page.documentId, name, now, now, SyncState.LocalOnly, draft = DraftState.NEW), listOf(page))
    }

    private suspend fun deleteFiles(unused: Set<ImageRef>) {
        images.delete(unused.toList()).onFailure { logger.w { "Unused image files were not deleted: $it" } }
    }

    private suspend fun deletePages(pages: List<PageId>) = pages.asReversed().forEach { page ->
        documents.deletePage(page).onFailure { logger.w { "A page of a stopped import was not deleted: $it" } }
    }

    /** Stops reading [content] once [job] is cancelled. */
    private class CancellableSource(content: Source, private val job: Job) : ForwardingSource(content) {
        override fun read(sink: Buffer, byteCount: Long): Long {
            job.ensureActive()
            return super.read(sink, byteCount)
        }
    }

    /** Result of a detection that did not run, so that its time is not measured. */
    private data object DetectionOff : Error
}
