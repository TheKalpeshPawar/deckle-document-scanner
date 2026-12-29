package com.thekalpeshpawar.documentscanner.core.imaging.render

import android.graphics.Bitmap
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.ImageWarper
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import org.opencv.android.Utils
import org.opencv.core.Mat

internal actual fun warpImage(source: DecodedImage, matrix: DoubleArray, size: PixelSize): DecodedImage {
    val pixels = Mat()
    val warped = Mat()
    try {
        Utils.bitmapToMat(source.bitmap, pixels)
        source.bitmap.recycle()
        ImageWarper.warp(pixels, warped, matrix, size.width, size.height)
        pixels.release()
        val result = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(warped, result)
        result.setHasAlpha(false)
        return DecodedImage(result)
    } finally {
        pixels.release()
        warped.release()
    }
}
