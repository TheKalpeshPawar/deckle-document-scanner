package com.thekalpeshpawar.documentscanner.core.ocr

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

actual fun emptyImage(): DecodedImage = error("Image tests run on Desktop or on an Android device")
