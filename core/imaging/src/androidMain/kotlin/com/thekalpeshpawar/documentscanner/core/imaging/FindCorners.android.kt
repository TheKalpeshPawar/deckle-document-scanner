package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.QuadFinder
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint

internal actual fun findCorners(image: DecodedImage): List<NormalizedPoint>? {
    val pixels = IntArray(image.width * image.height)
    image.bitmap.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
    return QuadFinder.find(pixels, image.width, image.height)
        ?.map { (x, y) -> normalized(x, y, image.width, image.height) }
}
