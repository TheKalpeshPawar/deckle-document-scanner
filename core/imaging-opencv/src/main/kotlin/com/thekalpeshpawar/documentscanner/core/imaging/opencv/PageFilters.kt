package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Order of the four channels of a pixel. */
enum class PixelOrder(internal val toGray: Int, internal val fromGray: Int) {
    RGBA(Imgproc.COLOR_RGBA2GRAY, Imgproc.COLOR_GRAY2RGBA),
    BGRA(Imgproc.COLOR_BGRA2GRAY, Imgproc.COLOR_GRAY2BGRA),
}

/** Page filters that change a four-channel image in place; their strength follows the image size, so a small copy looks like the full page. */
object PageFilters {
    /** Rows that are handled at once, which limits the extra memory. */
    private const val BAND_ROWS = 256

    /** Brightness relative to the paper, from 0 to 255, from which black and white shows white. */
    private const val EMPTY_PAPER_FROM = 225.0

    /** Brightness relative to the paper, from 0 to 255, below which a pixel counts as ink. */
    private const val INK_BELOW = 200

    /** Share of the ink that black and white turns completely black. */
    private const val SOLID_INK_SHARE = 0.3

    /** Darkest and brightest value from which black and white starts to show grey. */
    private val SOLID_INK = 90..170

    /** Brightness relative to the paper, from 0 to 255, from which auto-enhance shows white. */
    private const val WHITE_FROM = 235.0

    /** Brightest value that auto-enhance turns into black. */
    private const val MAX_BLACK_LEVEL = 90

    /** Share of the pixels that auto-enhance turns into black. */
    private const val BLACK_SHARE = 0.01

    /** Share of the longer edge over which sharpening acts. */
    private const val SHARPEN_RADIUS = 0.0006

    private const val SHARPEN_AMOUNT = 1.2

    /** Applies [filter] to [pixels]. */
    fun apply(filter: PageFilter, pixels: Mat, order: PixelOrder) = when (filter) {
        PageFilter.ORIGINAL -> Unit
        PageFilter.GRAYSCALE -> grayscale(pixels, order)
        PageFilter.BLACK_AND_WHITE -> blackAndWhite(pixels, order)
        PageFilter.AUTO_ENHANCE -> autoEnhance(pixels, order)
        PageFilter.SHARPEN -> sharpen(pixels, order)
    }

    /** Removes the colours of [pixels]. */
    private fun grayscale(pixels: Mat, order: PixelOrder) = withMats { mat ->
        val gray = mat()
        Imgproc.cvtColor(pixels, gray, order.toGray)
        Imgproc.cvtColor(gray, pixels, order.fromGray)
    }

    /** Turns [pixels] into dark ink on white paper; the edges of the ink stay smooth and faint ink stays grey. */
    private fun blackAndWhite(pixels: Mat, order: PixelOrder) = withMats { mat ->
        val gray = mat()
        Imgproc.cvtColor(pixels, gray, order.toGray)
        Background.of(gray).use { it.divideOut(gray) }
        val black = levelBelow(gray, INK_BELOW, SOLID_INK_SHARE).coerceIn(SOLID_INK)
        val gain = 255 / (EMPTY_PAPER_FROM - black)
        gray.convertTo(gray, -1, gain, -black * gain)
        Imgproc.cvtColor(gray, pixels, order.fromGray)
    }

    /** Removes shadows and colour casts from the paper of [pixels] and strengthens the ink; colours stay. */
    private fun autoEnhance(pixels: Mat, order: PixelOrder) = withMats { mat ->
        Background.of(pixels).use { it.divideOut(pixels) }
        val gray = mat()
        Imgproc.cvtColor(pixels, gray, order.toGray)
        val black = levelBelow(gray, 256, BLACK_SHARE).coerceAtMost(MAX_BLACK_LEVEL)
        val gain = 255 / (WHITE_FROM - black)
        pixels.convertTo(pixels, -1, gain, -black * gain)
    }

    /** Strengthens the edges in the brightness of [pixels]. */
    private fun sharpen(pixels: Mat, order: PixelOrder) = withMats { mat ->
        val gray = mat()
        val blurred = mat()
        Imgproc.cvtColor(pixels, gray, order.toGray)
        val radius = (maxOf(pixels.cols(), pixels.rows()) * SHARPEN_RADIUS).coerceAtLeast(0.6)
        Imgproc.GaussianBlur(gray, blurred, Size(), radius)
        pixels.forEachBand { band, rows ->
            withMats { bandMat ->
                val edges = bandMat()
                val allEdges = bandMat()
                Core.subtract(gray.rowRange(rows.first, rows.last + 1), blurred.rowRange(rows.first, rows.last + 1), edges, Mat(), CvType.CV_16S)
                Core.merge(listOf(edges, edges, edges, edges), allEdges)
                Core.scaleAdd(allEdges, SHARPEN_AMOUNT, wide(band, bandMat()), allEdges)
                allEdges.convertTo(band, band.type())
            }
        }
    }

    private fun wide(band: Mat, target: Mat): Mat = target.also { band.convertTo(it, CvType.CV_16S) }

    /** The value below which [share] of those pixels of [gray] lie that are darker than [limit]; 0 when there are none. */
    private fun levelBelow(gray: Mat, limit: Int, share: Double): Int {
        val counts = LongArray(256)
        val row = ByteArray(gray.cols())
        val step = (gray.rows() / 500).coerceAtLeast(1)
        for (y in 0 until gray.rows() step step) {
            gray.get(y, 0, row)
            row.forEach { counts[it.toInt() and 0xFF]++ }
        }
        val total = counts.take(limit).sum()
        var seen = 0L
        return (0 until limit).first { level ->
            seen += counts[level]
            seen >= total * share
        }
    }

    /** Calls [action] with every group of rows of this image. */
    internal fun Mat.forEachBand(action: (band: Mat, rows: IntRange) -> Unit) {
        for (first in 0 until rows() step BAND_ROWS) {
            val last = minOf(first + BAND_ROWS, rows()) - 1
            val band = rowRange(first, last + 1)
            try {
                action(band, first..last)
            } finally {
                band.release()
            }
        }
    }
}

/** The smallest odd number from [size] on, at least [smallest]. */
internal fun oddSize(size: Double, smallest: Int): Int = maxOf(size.toInt(), smallest) or 1

/** Gives [work] a function that creates images, which are released afterwards. */
internal fun <T> withMats(work: (mat: () -> Mat) -> T): T {
    val mats = mutableListOf<Mat>()
    try {
        return work { Mat().also { mats += it } }
    } finally {
        mats.forEach { it.release() }
    }
}
