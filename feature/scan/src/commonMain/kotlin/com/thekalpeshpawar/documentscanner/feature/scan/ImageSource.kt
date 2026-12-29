package com.thekalpeshpawar.documentscanner.feature.scan

import okio.Source

/** An image the user picked, for example a photo of the gallery. */
fun interface ImageSource {
    /** Opens the file, or returns null when that is not possible. The caller closes it. */
    suspend fun open(): Source?
}
