package com.thekalpeshpawar.documentscanner.core.image.storage

import android.graphics.Bitmap

/** An image held in an Android [bitmap]. */
actual class DecodedImage(val bitmap: Bitmap) {
    actual val width: Int get() = bitmap.width
    actual val height: Int get() = bitmap.height
}
