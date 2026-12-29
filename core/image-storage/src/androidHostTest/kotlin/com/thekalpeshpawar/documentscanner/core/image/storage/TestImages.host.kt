package com.thekalpeshpawar.documentscanner.core.image.storage

actual fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage =
    error("Image tests run on Desktop or on an Android device")

actual fun DecodedImage.colorAt(x: Int, y: Int): Int = error("Image tests run on Desktop or on an Android device")
