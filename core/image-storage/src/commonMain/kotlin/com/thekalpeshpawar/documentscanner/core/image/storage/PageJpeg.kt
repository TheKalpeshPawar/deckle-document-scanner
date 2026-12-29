package com.thekalpeshpawar.documentscanner.core.image.storage

/** A JPEG file without metadata. */
class PageJpeg(
    val bytes: ByteArray,
    /** Width in pixels. */
    val width: Int,
    /** Height in pixels. */
    val height: Int,
    /** True for one channel, false for three. */
    val isGray: Boolean,
)

/** This image as a JPEG file with [quality] from 0 to 100. */
fun DecodedImage.toPageJpeg(quality: Int): PageJpeg = checkNotNull(plainJpegOf(encodeJpeg(this, quality), keepsProfile = false))

private const val MARKER = 0xFF
private const val START_OF_IMAGE = 0xD8
private const val END_OF_IMAGE = 0xD9
private const val START_OF_SCAN = 0xDA
private const val COLOR_PROFILE = 0xE2

/** Segment that tells how the colour channels are stored. */
private const val ADOBE = 0xEE

/** Headers of baseline, extended and progressive images. */
private val frameHeaders = 0xC0..0xC2

/** Restart markers inside the image data. */
private val restarts = 0xD0..0xD7

/** Huffman tables, quantization tables and the restart interval. */
private val tables = setOf(0xC4, 0xDB, 0xDD)

/**
 * The image in the JPEG file [bytes] with only the segments needed to decode it; everything after its end is left out.
 * Returns null when it is damaged or of a rare kind, and when it has a colour profile that [keepsProfile] forbids to drop.
 */
internal fun plainJpegOf(bytes: ByteArray, keepsProfile: Boolean = true): PageJpeg? {
    fun at(index: Int) = bytes.getOrNull(index)?.let { it.toInt() and 0xFF } ?: -1
    fun number(index: Int) = if (index + 1 < bytes.size) (at(index) shl 8) or at(index + 1) else -1
    if (at(0) != MARKER || at(1) != START_OF_IMAGE) return null
    val kept = mutableListOf(0 until 2)
    var frame = -1
    var position = 2
    while (true) {
        if (at(position) != MARKER) return null
        val kind = at(position + 1)
        if (kind == MARKER) {
            position++
            continue
        }
        if (kind == END_OF_IMAGE) {
            kept += position until position + 2
            break
        }
        val length = number(position + 2)
        var end = position + 2 + length
        if (length < 2 || end > bytes.size) return null
        when (kind) {
            in frameHeaders -> if (frame < 0) frame = position + 4 else return null
            START_OF_SCAN -> while (end < bytes.size && !(at(end) == MARKER && at(end + 1) != 0 && at(end + 1) !in restarts)) end++
            COLOR_PROFILE -> if (keepsProfile) return null
        }
        if (kind in frameHeaders || kind == START_OF_SCAN || kind in tables || kind == ADOBE) {
            kept += position until end
        } else if (kind !in 0xE0..0xEF && kind != 0xFE) {
            return null
        }
        position = end
    }
    val channels = at(frame + 5)
    val (height, width) = number(frame + 1) to number(frame + 3)
    if (frame < 0 || at(frame) != 8 || channels != 1 && channels != 3 || width < 1 || height < 1) return null
    val plain = ByteArray(kept.sumOf { it.last - it.first + 1 })
    var written = 0
    kept.forEach { part ->
        bytes.copyInto(plain, written, part.first, part.last + 1)
        written += part.last - part.first + 1
    }
    return PageJpeg(plain, width, height, isGray = channels == 1)
}
