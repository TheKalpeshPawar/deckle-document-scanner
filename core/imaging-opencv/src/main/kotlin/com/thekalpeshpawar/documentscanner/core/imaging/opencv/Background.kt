package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import com.thekalpeshpawar.documentscanner.core.imaging.opencv.PageFilters.forEachBand
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Longest edge in pixels of the copy in which the background is estimated. */
private const val ESTIMATE_EDGE = 400

/** Share of the longer edge up to which dark things count as content and not as a shadow. */
private const val CONTENT_SIZE = 0.13

/** Share of the longer edge over which the background is smoothed. */
private const val SMOOTHING = 0.02

/** Brightness relative to the paper up to which a large area counts as dark content. */
private const val DARK_CONTENT = 0.4

/** Brightness relative to the paper from which a large area counts as paper in a shadow. */
private const val SHADOWED_PAPER = 0.55

/** Brightness of the empty paper of a photographed page in each channel, held as the small image [estimate]. */
internal class Background private constructor(private val estimate: Mat) : AutoCloseable {
    /** Divides every pixel of [image] by the background, so that empty paper becomes 255. */
    fun divideOut(image: Mat) {
        val scaleX = estimate.cols().toDouble() / image.cols()
        val scaleY = estimate.rows().toDouble() / image.rows()
        image.forEachBand { band, rows ->
            withMats { mat ->
                val toEstimate = mat().apply { create(2, 3, CvType.CV_64F) }
                toEstimate.put(0, 0, scaleX, 0.0, scaleX / 2 - 0.5, 0.0, scaleY, (rows.first + 0.5) * scaleY - 0.5)
                val background = mat()
                Imgproc.warpAffine(
                    estimate,
                    background,
                    toEstimate,
                    band.size(),
                    Imgproc.INTER_LINEAR or Imgproc.WARP_INVERSE_MAP,
                    Core.BORDER_REPLICATE,
                )
                Core.divide(band, background, band, 255.0)
            }
        }
    }

    override fun close() = estimate.release()

    companion object {
        fun of(image: Mat): Background = withMats { mat ->
            val longEdge = maxOf(image.cols(), image.rows())
            val scale = minOf(1.0, ESTIMATE_EDGE.toDouble() / longEdge)
            val size = Size(
                Math.round(image.cols() * scale).coerceAtLeast(1).toDouble(),
                Math.round(image.rows() * scale).coerceAtLeast(1).toDouble(),
            )
            val small = mat()
            Imgproc.resize(image, small, size, 0.0, 0.0, Imgproc.INTER_AREA)
            val estimateEdge = maxOf(size.width, size.height)
            val estimate = Mat()
            morph(small, estimate, Imgproc.MORPH_CLOSE, oddSize(estimateEdge * CONTENT_SIZE, smallest = 3).toDouble())
            coverDarkContent(estimate)
            Imgproc.GaussianBlur(estimate, estimate, Size(), (estimateEdge * SMOOTHING).coerceAtLeast(0.5))
            Background(estimate)
        }

        /** Replaces large dark areas of [estimate] by the brightest paper, so that they stay dark on the page. */
        private fun coverDarkContent(estimate: Mat) {
            val channels = estimate.channels()
            val colors = minOf(channels, 3)
            val values = ByteArray(estimate.rows() * estimate.cols() * channels)
            estimate.get(0, 0, values)
            fun value(index: Int) = values[index].toInt() and 0xFF
            fun brightness(pixel: Int) = (0 until colors).sumOf { value(pixel + it) }
            val pixels = values.indices step channels
            val paperPixel = pixels.maxBy { brightness(it) }
            val paper = IntArray(channels) { value(paperPixel + it) }
            val paperBrightness = brightness(paperPixel).coerceAtLeast(1)
            for (pixel in pixels) {
                val relative = brightness(pixel).toDouble() / paperBrightness
                val share = ((relative - DARK_CONTENT) / (SHADOWED_PAPER - DARK_CONTENT)).coerceIn(0.0, 1.0)
                for (channel in 0 until channels) {
                    values[pixel + channel] = (value(pixel + channel) * share + paper[channel] * (1 - share)).toInt().toByte()
                }
            }
            estimate.put(0, 0, values)
        }
    }
}
