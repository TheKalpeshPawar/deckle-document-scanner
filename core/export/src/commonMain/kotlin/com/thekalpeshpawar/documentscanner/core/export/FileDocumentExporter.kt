package com.thekalpeshpawar.documentscanner.core.export

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.image.storage.PageJpeg
import com.thekalpeshpawar.documentscanner.core.image.storage.fileResult
import com.thekalpeshpawar.documentscanner.core.image.storage.toPageJpeg
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.math.pow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/** JPEG quality of drawn pages, from 0 to 100. */
private const val EXPORT_JPEG_QUALITY = 85

/** Pages that are drawn to estimate the size of an export. */
private const val SAMPLE_COUNT = 4

/** Longest edge in pixels of these pages. */
private const val SAMPLE_EDGE = 1024

/** How the file size grows with the number of pixels; details of a larger copy are smoother, so it is less than 1. */
private const val SIZE_GROWTH = 0.8

/** Time after which files that were never discarded are deleted. */
private val KEPT_FOR = 1.days

private const val PDF = "application/pdf"
private const val JPEG = "image/jpeg"

/** [DocumentExporter] with one folder per export below [root]. */
class FileDocumentExporter(
    private val renderer: PageRenderer,
    private val images: PageImageStore,
    private val scheduler: PageScheduler,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    private val root: Path,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : DocumentExporter {
    override fun export(name: DocumentName, pages: List<Page>, format: ExportFormat): Flow<ExportProgress> = flow {
        require(pages.isNotEmpty()) { "an export needs at least one page" }
        val folder = root / Uuid.random().toString()
        var isFinished = false
        try {
            val result = try {
                orStop(files { Result.Success(prepare(folder)) })
                val parts = drawPages(folder, name.value, pages, format)
                when (format) {
                    ExportFormat.IMAGES -> parts.map { ExportedFile(it.path, JPEG, it.image.byteCount) }
                    ExportFormat.PDF -> listOf(assemblePdf(folder, name.value, parts))
                }.let { ExportProgress.Finished(it) }
            } catch (stop: ExportStopped) {
                ExportProgress.Failed(stop.error)
            }
            isFinished = result is ExportProgress.Finished
            if (!isFinished) deleteFolder(folder)
            emit(result)
        } finally {
            if (!isFinished) deleteFolder(folder)
        }
    }

    override suspend fun estimateBytes(pages: List<Page>): Long? {
        val step = (pages.size / SAMPLE_COUNT).coerceAtLeast(1)
        val samples = pages.filterIndexed { index, _ -> index % step == 0 }.map { page -> estimateBytes(page) ?: return null }
        return if (samples.isEmpty()) null else (samples.average() * pages.size).toLong()
    }

    private suspend fun estimateBytes(page: Page): Long? {
        val size = renderer.size(page).getOrNull() ?: return null
        val load = renderer.load(page, SAMPLE_EDGE).getOrNull() ?: return null
        return scheduler.run(WorkKind.PREVIEW, load) {
            if (page.isUnedited) images.plainJpeg(page.original).getOrNull()?.let { return@run Result.Success(it.bytes.size.toLong()) }
            renderer.render(page, SAMPLE_EDGE).map { sample ->
                val growth = size.width.toDouble() * size.height / (sample.width.toDouble() * sample.height)
                (sample.toPageJpeg(EXPORT_JPEG_QUALITY).bytes.size * growth.pow(SIZE_GROWTH)).toLong()
            }
        }.getOrNull()
    }

    override suspend fun discard(files: List<ExportedFile>) = files.mapNotNull { it.path.parent }.distinct().forEach { deleteFolder(it) }

    /** Draws all [pages] in parallel and stores each one as a file. */
    private suspend fun FlowCollector<ExportProgress>.drawPages(
        folder: Path,
        name: String,
        pages: List<Page>,
        format: ExportFormat,
    ): List<PagePart> = coroutineScope {
        val finished = Channel<IndexedValue<PagePart>>()
        emit(ExportProgress.Running(0, pages.size))
        pages.forEachIndexed { index, page ->
            launch {
                val file = if (format == ExportFormat.PDF) "$index.part" else ExportNames.image(name, index + 1, pages.size)
                finished.send(IndexedValue(index, orStop(drawPage(page, folder / file, format))))
            }
        }
        val parts = arrayOfNulls<PagePart>(pages.size)
        repeat(pages.size) { count ->
            val (index, part) = finished.receive()
            parts[index] = part
            emit(ExportProgress.Running(count + 1, pages.size))
        }
        parts.map { checkNotNull(it) }
    }

    private suspend fun drawPage(page: Page, path: Path, format: ExportFormat): Result<PagePart, DataError.Local> {
        val rotation = if (format == ExportFormat.PDF) page.transform.seenRotation else Rotation.NONE
        val drawn = if (format == ExportFormat.PDF) page.copy(transform = page.transform.copy(rotation = Rotation.NONE)) else page
        val load = when (val result = renderer.load(drawn)) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        return scheduler.run(WorkKind.EXPORT, load) {
            when (val jpeg = jpegOf(drawn)) {
                is Result.Error -> jpeg
                is Result.Success -> files {
                    fileSystem.write(path) { write(jpeg.data.bytes) }
                    val image = with(jpeg.data) { PdfImage(width, height, isGray, bytes.size.toLong()) }
                    Result.Success(PagePart(path, image, rotation))
                }
            }
        }
    }

    /** The finished [page]; an image without edits keeps its compressed pixels. */
    private suspend fun jpegOf(page: Page): Result<PageJpeg, DataError.Local> {
        if (page.isUnedited) {
            when (val stored = images.plainJpeg(page.original)) {
                is Result.Error -> return stored
                is Result.Success -> stored.data?.let { return Result.Success(it) }
            }
        }
        return renderer.render(page).map { image -> withContext(dispatchers.default) { image.toPageJpeg(EXPORT_JPEG_QUALITY) } }
    }

    /** Joins [parts] to one PDF file and deletes each part once it is copied. */
    private suspend fun assemblePdf(folder: Path, name: String, parts: List<PagePart>): ExportedFile = orStop(
        files {
            val path = folder / ExportNames.pdf(name)
            fileSystem.sink(path).buffer().use { sink ->
                val pdf = PdfWriter(sink, name)
                parts.forEach { part ->
                    currentCoroutineContext().ensureActive()
                    fileSystem.source(part.path).use { pdf.addPage(part.image, part.rotation, it) }
                    fileSystem.delete(part.path)
                }
                pdf.finish()
            }
            Result.Success(ExportedFile(path, PDF, checkNotNull(fileSystem.metadata(path).size)))
        },
    )

    /** Creates [folder] and deletes the folders of exports that are long over. */
    private fun prepare(folder: Path) {
        val oldest = (clock.now() - KEPT_FOR).toEpochMilliseconds()
        fileSystem.listOrNull(root).orEmpty()
            .filter { path -> (fileSystem.metadataOrNull(path)?.lastModifiedAtMillis ?: Long.MAX_VALUE) < oldest }
            .forEach { delete(it) }
        fileSystem.createDirectories(folder)
    }

    private suspend fun deleteFolder(folder: Path) = withContext(NonCancellable + dispatchers.io) { delete(folder) }

    /** Deletes [folder] as far as possible; a later export tries again. */
    private fun delete(folder: Path) {
        try {
            fileSystem.deleteRecursively(folder)
        } catch (_: IOException) {
            return
        }
    }

    private suspend fun <T> files(block: suspend () -> Result<T, DataError.Local>): Result<T, DataError.Local> =
        withContext(dispatchers.io) { fileResult { block() } }

    private fun <T> orStop(result: Result<T, DataError.Local>): T = when (result) {
        is Result.Error -> throw ExportStopped(result.error)
        is Result.Success -> result.data
    }
}

/** True when the finished page is the original photo. */
private val Page.isUnedited: Boolean get() = (warped == null || isReceived) && cropQuad == CropQuad.FULL && transform == PageTransform()

/** A drawn page in a file. */
private class PagePart(val path: Path, val image: PdfImage, val rotation: Rotation)

/** Stops the drawing of all pages because one failed with [error]. */
private class ExportStopped(val error: DataError.Local) : Exception()

/** The quarter turns as they are seen when they are applied after the flips instead of before. */
private val PageTransform.seenRotation: Rotation
    get() = if (flipHorizontal == flipVertical) rotation else Rotation.fromDegrees(-rotation.degrees)
