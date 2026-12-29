package com.thekalpeshpawar.documentscanner.core.imaging.render

import android.graphics.Bitmap
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.PageFilters
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.PixelOrder
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import org.opencv.android.Utils
import org.opencv.core.Mat

internal actual fun filterImage(image: DecodedImage, filter: PageFilter): DecodedImage {
    val pixels = Mat()
    try {
        Utils.bitmapToMat(image.bitmap, pixels)
        PageFilters.apply(filter, pixels, PixelOrder.RGBA)
        val result = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(pixels, result)
        result.setHasAlpha(false)
        return DecodedImage(result)
    } finally {
        pixels.release()
    }
}
