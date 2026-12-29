package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.QuadFinder
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint

internal actual fun findCorners(image: DecodedImage): List<NormalizedPoint>? {
    val pixels = image.image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
    return QuadFinder.find(pixels, image.width, image.height)
        ?.map { (x, y) -> normalized(x, y, image.width, image.height) }
}
