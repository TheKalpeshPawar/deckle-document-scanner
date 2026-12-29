package com.thekalpeshpawar.documentscanner.core.image.storage

/** How a stored photo is turned upright: mirrored left to right first, then rotated clockwise. */
internal enum class ExifOrientation(
    /** Value of the EXIF orientation tag. */
    val tagValue: Int,
    val isMirrored: Boolean,
    /** Clockwise quarter turns, from 0 to 3. */
    val quarterTurns: Int,
) {
    NORMAL(1, false, 0),
    MIRRORED(2, true, 0),
    ROTATED_180(3, false, 2),
    MIRRORED_ROTATED_180(4, true, 2),
    MIRRORED_ROTATED_270(5, true, 3),
    ROTATED_90(6, false, 1),
    MIRRORED_ROTATED_90(7, true, 1),
    ROTATED_270(8, false, 3),
    ;

    /** True when width and height swap. */
    val isSideways: Boolean get() = quarterTurns % 2 == 1

    companion object {
        /** Reads the orientation from the first [bytes] of a JPEG file; other formats and files without the tag are [NORMAL]. */
        fun ofJpeg(bytes: ByteArray): ExifOrientation {
            val tagValue = exifStart(bytes)?.let { orientationTag(bytes, it) }
            return entries.firstOrNull { it.tagValue == tagValue } ?: NORMAL
        }
    }
}

private const val START_OF_IMAGE = 0xFFD8
private const val APP1_MARKER = 0xFFE1
private const val START_OF_SCAN = 0xFFDA
private const val ORIENTATION_TAG = 0x0112
private const val IFD_ENTRY_SIZE = 12
private val EXIF_HEADER = "Exif".encodeToByteArray() + byteArrayOf(0, 0)

/** Offset of the TIFF data inside the EXIF segment, or null when there is none. */
private fun exifStart(bytes: ByteArray): Int? {
    if (bytes.number(0, 2) != START_OF_IMAGE) return null
    var position = 2
    while (true) {
        val marker = bytes.number(position, 2) ?: return null
        val length = bytes.number(position + 2, 2) ?: return null
        if (marker == START_OF_SCAN || marker < 0xFF00 || length < 2) return null
        val content = position + 4
        if (marker == APP1_MARKER && EXIF_HEADER.indices.all { bytes.getOrNull(content + it) == EXIF_HEADER[it] }) {
            return content + EXIF_HEADER.size
        }
        position += 2 + length
    }
}

/** Value of the orientation tag in the first directory of the TIFF data at [tiff]. */
private fun orientationTag(bytes: ByteArray, tiff: Int): Int? {
    val isLittleEndian = when (bytes.number(tiff, 2)) {
        0x4949 -> true
        0x4D4D -> false
        else -> return null
    }
    val directory = tiff + (bytes.number(tiff + 4, 4, isLittleEndian) ?: return null)
    val count = bytes.number(directory, 2, isLittleEndian) ?: return null
    return (0 until count).map { directory + 2 + it * IFD_ENTRY_SIZE }
        .firstOrNull { bytes.number(it, 2, isLittleEndian) == ORIENTATION_TAG }
        ?.let { bytes.number(it + 8, 2, isLittleEndian) }
}

/** Unsigned number of [size] bytes at [offset], or null outside the array. */
private fun ByteArray.number(offset: Int, size: Int, isLittleEndian: Boolean = false): Int? {
    if (offset < 0 || offset > this.size - size) return null
    val digits = (0 until size).map { this[offset + it].toInt() and 0xFF }
    return (if (isLittleEndian) digits.reversed() else digits).fold(0) { value, digit -> (value shl 8) or digit }
}
