package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

/** This image in the type that Compose draws. */
expect fun DecodedImage.toImageBitmap(): ImageBitmap
