package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.PageFilters
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.PixelOrder
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import java.awt.image.BufferedImage
import org.opencv.core.CvType
import org.opencv.core.Mat

internal actual fun filterImage(image: DecodedImage, filter: PageFilter): DecodedImage {
    val buffer = pixelBuffer(image.width, image.height)
    buffer.asIntBuffer().put(image.image.pixels)
    val pixels = Mat(image.height, image.width, CvType.CV_8UC4, buffer)
    try {
        PageFilters.apply(filter, pixels, PixelOrder.BGRA)
        val result = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        buffer.asIntBuffer().get(result.pixels)
        return DecodedImage(result)
    } finally {
        pixels.release()
    }
}
