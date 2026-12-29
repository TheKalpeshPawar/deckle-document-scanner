package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import kotlin.math.ceil
import kotlinx.coroutines.withContext

/** Longest edge in pixels of a page in full resolution; an A4 page at 600 dpi has 7016. */
internal const val MAX_PAGE_EDGE = 8000

/** Images in memory at once while a page is drawn: the source, its copy for OpenCV and the result. */
private const val IMAGE_COPIES = 3

/** Images in memory at once while a filter is applied: the page, its copy for OpenCV, the working images and the result. */
internal const val FILTER_COPIES = 4

/** [PageRenderer] that applies all geometric edits in one OpenCV transform; `loadOpenCv` must have run before. */
class OpenCvPageRenderer(
    private val images: PageImageStore,
    private val filters: ImageFilters,
    private val dispatchers: DispatcherProvider,
) : PageRenderer {
    override suspend fun size(page: Page): Result<PixelSize, DataError.Local> = plan(page, null).map { it.target }

    override suspend fun load(page: Page, maxEdge: Int?): Result<ImageLoad, DataError.Local> = plan(page, maxEdge).map { it.load }

    override suspend fun render(page: Page, maxEdge: Int?): Result<DecodedImage, DataError.Local> =
        when (val plan = plan(page, maxEdge)) {
            is Result.Error -> plan
            is Result.Success -> images.load(plan.data.image, plan.data.sourceEdge).map { source ->
                withContext(dispatchers.default) { filters.apply(plan.data.draw(source), page.transform.filter) }
            }
        }

    private suspend fun plan(page: Page, maxEdge: Int?): Result<RenderPlan, DataError.Local> {
        val warped = page.warped
        val image = warped ?: page.original
        val quad = if (warped == null) page.cropQuad else CropQuad.FULL
        return images.size(image).map { size ->
            RenderPlan(image, size, pageLayout(size, quad, page.transform), minOf(maxEdge ?: MAX_PAGE_EDGE, MAX_PAGE_EDGE), page.transform.filter)
        }
    }
}

/** How [image] of [imageSize] becomes a page whose longer edge has at most [maxEdge] pixels. */
internal class RenderPlan(
    val image: ImageRef,
    imageSize: PixelSize,
    private val layout: PageLayout,
    maxEdge: Int,
    filter: PageFilter,
) {
    /** Size of the drawn page. */
    val target: PixelSize = layout.sizeWithin(maxEdge)

    /** Longest edge at which [image] is decoded. */
    val sourceEdge: Int =
        ceil(maxOf(imageSize.width, imageSize.height) * layout.scaleWithin(maxEdge)).toInt().coerceAtLeast(1)

    val load: ImageLoad = run {
        val scale = layout.scaleWithin(maxEdge)
        val source = PixelSize(ceil(imageSize.width * scale).toInt(), ceil(imageSize.height * scale).toInt())
        val largest = listOf(source, target).maxBy { it.width.toLong() * it.height }
        ImageLoad(largest.width, largest.height, if (filter == PageFilter.ORIGINAL) IMAGE_COPIES else FILTER_COPIES)
    }

    /** Draws the page from the decoded [source], which must not be used afterwards. */
    fun draw(source: DecodedImage): DecodedImage {
        val sourceSize = PixelSize(source.width, source.height)
        val transform = layout.pixelTransform(sourceSize, target)
        if (sourceSize == target && transform.keepsPixels(sourceSize)) return source
        return warpImage(source, transform.values, target)
    }
}

/**
 * Draws [source] into a new image of [size] and frees [source].
 * [matrix] holds the nine values, row by row, that map pixel centres of the source to the new image.
 */
internal expect fun warpImage(source: DecodedImage, matrix: DoubleArray, size: PixelSize): DecodedImage
