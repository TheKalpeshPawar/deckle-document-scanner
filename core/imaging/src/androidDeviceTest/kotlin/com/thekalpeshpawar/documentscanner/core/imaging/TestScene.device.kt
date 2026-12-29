package com.thekalpeshpawar.documentscanner.core.imaging

import android.graphics.Bitmap
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

actual fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage {
    val pixels = IntArray(width * height) { color(it % width, it / width) or (0xFF shl 24) }
    return DecodedImage(Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888))
}

actual fun DecodedImage.colorAt(x: Int, y: Int): Int = bitmap.getPixel(x, y) and 0xFFFFFF
