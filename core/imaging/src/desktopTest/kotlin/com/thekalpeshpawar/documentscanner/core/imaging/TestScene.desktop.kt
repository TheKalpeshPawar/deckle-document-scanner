package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import java.awt.image.BufferedImage

actual fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until height) for (x in 0 until width) image.setRGB(x, y, color(x, y))
    return DecodedImage(image)
}

actual fun DecodedImage.colorAt(x: Int, y: Int): Int = image.getRGB(x, y) and 0xFFFFFF
