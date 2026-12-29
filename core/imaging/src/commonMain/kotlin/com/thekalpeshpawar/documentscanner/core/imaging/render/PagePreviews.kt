package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val BYTES_PER_PIXEL = 4L

/** Largest size of the preview cache. */
private const val MAX_CACHE_BYTES = 128L * 1024 * 1024

/** Bytes that previews may use when the app may use [memoryLimit] bytes: one eighth of it, at most 128 MB. */
internal fun previewCacheBytes(memoryLimit: Long): Long = minOf(memoryLimit / 8, MAX_CACHE_BYTES)

/** Bytes of memory that the app may use. */
internal expect fun memoryLimit(): Long

/** Small finished pages for the screen; the ones used last are kept in memory, up to [capacity] bytes. */
class PagePreviews(
    private val renderer: PageRenderer,
    private val filters: ImageFilters,
    private val scheduler: PageScheduler,
    private val capacity: Long,
) {
    private val mutex = Mutex()

    /** Kept previews, from the longest unused to the last used one. */
    private val cache = LinkedHashMap<PreviewKey, DecodedImage>()

    /** The finished [page] with its longer edge at most [maxEdge] pixels. */
    suspend fun load(page: Page, maxEdge: Int): Result<DecodedImage, DataError.Local> {
        val key = PreviewKey(page.warped ?: page.original, page.cropQuad.takeIf { page.warped == null }, page.transform, maxEdge)
        cached(key)?.let { return Result.Success(it) }
        val filter = page.transform.filter
        val result = if (filter == PageFilter.ORIGINAL) {
            draw(page, maxEdge)
        } else {
            val unfiltered = page.copy(transform = page.transform.copy(filter = PageFilter.ORIGINAL))
            when (val image = load(unfiltered, maxEdge)) {
                is Result.Error -> image
                is Result.Success -> scheduler.run(WorkKind.PREVIEW, ImageLoad(image.data.width, image.data.height, copies = FILTER_COPIES)) {
                    image.map { filters.apply(it, filter) }
                }
            }
        }
        return result.onSuccess { keep(key, it) }
    }

    private suspend fun draw(page: Page, maxEdge: Int): Result<DecodedImage, DataError.Local> =
        when (val load = renderer.load(page, maxEdge)) {
            is Result.Error -> load
            is Result.Success -> scheduler.run(WorkKind.PREVIEW, load.data) { renderer.render(page, maxEdge) }
        }

    private suspend fun cached(key: PreviewKey): DecodedImage? = mutex.withLock {
        cache.remove(key)?.also { cache[key] = it }
    }

    private suspend fun keep(key: PreviewKey, image: DecodedImage) = mutex.withLock {
        if (image.bytes > capacity) return@withLock
        cache.remove(key)
        cache[key] = image
        var used = cache.values.sumOf { it.bytes }
        val oldest = cache.entries.iterator()
        while (used > capacity) {
            used -= oldest.next().value.bytes
            oldest.remove()
        }
    }
}

private val DecodedImage.bytes: Long get() = width.toLong() * height * BYTES_PER_PIXEL

/** Everything that decides how a preview looks. */
private data class PreviewKey(
    val image: ImageRef,
    /** The crop, or null when [image] is already de-skewed. */
    val quad: CropQuad?,
    val transform: PageTransform,
    val maxEdge: Int,
)
