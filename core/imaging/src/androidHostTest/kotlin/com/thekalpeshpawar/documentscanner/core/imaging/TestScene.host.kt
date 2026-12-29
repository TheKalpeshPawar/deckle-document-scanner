package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

actual fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage =
    error("Image tests run on Desktop or on an Android device")

actual fun DecodedImage.colorAt(x: Int, y: Int): Int = error("Image tests run on Desktop or on an Android device")
