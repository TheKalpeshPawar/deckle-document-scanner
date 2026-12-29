package com.thekalpeshpawar.documentscanner.core.image.storage

import java.awt.image.BufferedImage

/** An image held in an AWT [image] of type `TYPE_INT_RGB`. */
actual class DecodedImage(val image: BufferedImage) {
    actual val width: Int get() = image.width
    actual val height: Int get() = image.height
}
