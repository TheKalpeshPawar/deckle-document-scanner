package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import kotlinx.coroutines.withContext

/** Longest edge in pixels of the copy that detection works on. */
private const val DETECTION_MAX_EDGE = 1024

/** [QuadDetector] that looks for the outline with OpenCV; [loadOpenCv] must have run before. */
class OpenCvQuadDetector(
    private val images: PageImageStore,
    private val dispatchers: DispatcherProvider,
) : QuadDetector {
    override suspend fun detect(image: ImageRef): Result<CropQuad, DataError.Local> =
        images.load(image, DETECTION_MAX_EDGE).map { copy ->
            withContext(dispatchers.default) {
                findCorners(copy)?.let { CropQuad.fromPoints(it).getOrNull() } ?: CropQuad.FULL
            }
        }
}

/** The corners of the document in [image] in any order, or null when none is found. */
internal expect fun findCorners(image: DecodedImage): List<NormalizedPoint>?

/** The centre of the pixel at [x] and [y] as fractions of an image of [width] by [height] pixels. */
internal fun normalized(x: Double, y: Double, width: Int, height: Int): NormalizedPoint =
    NormalizedPoint(((x + 0.5) / width).toFloat(), ((y + 0.5) / height).toFloat())
