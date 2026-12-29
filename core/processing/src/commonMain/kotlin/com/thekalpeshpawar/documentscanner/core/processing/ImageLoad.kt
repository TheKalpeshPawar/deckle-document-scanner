package com.thekalpeshpawar.documentscanner.core.processing

/** Pixels from which an image counts as a full-size page. */
private const val FULL_SIZE_PIXELS = 4_000_000L

private const val BYTES_PER_PIXEL = 4L

/** The decoded images that a task holds in memory. */
data class ImageLoad(
    /** Width in pixels of the largest image. */
    val width: Int,
    /** Height in pixels of the largest image. */
    val height: Int,
    /** Number of images of this size in memory at once, for example 2 for a source and its result. */
    val copies: Int = 1,
) {
    init {
        require(width > 0 && height > 0 && copies > 0) { "Invalid image load: $width x $height, $copies copies" }
    }

    /** Memory needed for all copies. */
    val bytes: Long get() = width.toLong() * height * BYTES_PER_PIXEL * copies

    /** True for a page in its original size, false for a small copy such as the one for edge detection. */
    val isFullSize: Boolean get() = width.toLong() * height >= FULL_SIZE_PIXELS
}
