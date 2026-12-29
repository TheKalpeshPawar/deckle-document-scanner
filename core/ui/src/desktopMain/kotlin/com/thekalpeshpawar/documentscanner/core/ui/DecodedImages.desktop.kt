package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

actual fun DecodedImage.toImageBitmap(): ImageBitmap = image.toComposeImageBitmap()
