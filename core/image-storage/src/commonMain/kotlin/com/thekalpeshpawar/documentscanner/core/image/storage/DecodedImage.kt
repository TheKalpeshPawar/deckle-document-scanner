package com.thekalpeshpawar.documentscanner.core.image.storage

/** An upright, opaque image in memory, held in the bitmap type of the platform. */
expect class DecodedImage {
    /** Width in pixels. */
    val width: Int

    /** Height in pixels. */
    val height: Int
}
