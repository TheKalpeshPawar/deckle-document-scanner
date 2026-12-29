package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import kotlin.math.roundToInt
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Finds the outline of a document in a colour image. */
object QuadFinder {
    /** Longest edge in pixels of the copy that is searched. */
    private const val SEARCH_EDGE = 512

    /** Width in pixels of the dark lines, such as ink, that are blended into the paper. */
    private const val INK_WIDTH = 9.0

    /** Smallest score of an outline that counts as a document. */
    private const val MIN_SCORE = 0.605

    /** Size in pixels of the squares in which only one outline is scored for each corner. */
    private const val SAME_CORNER = 4

    /**
     * Finds the document in an image given as `0xRRGGBB` pixels. A side that continues outside the image is the image border.
     * Returns its corners as x and y in pixels, clockwise from the top left, or null when nothing qualifies.
     */
    fun find(pixels: IntArray, width: Int, height: Int): List<Pair<Double, Double>>? = withMats { mat ->
        val colors = mat().apply { create(height, width, CvType.CV_8UC3) }
        colors.put(0, 0, ByteArray(pixels.size * 3) { (pixels[it / 3] shr (16 - it % 3 * 8)).toByte() })
        val scale = minOf(1.0, SEARCH_EDGE.toDouble() / maxOf(width, height))
        val size = Size((width * scale).roundToInt().coerceAtLeast(1).toDouble(), (height * scale).roundToInt().coerceAtLeast(1).toDouble())
        val small = mat()
        Imgproc.resize(colors, small, size, 0.0, 0.0, Imgproc.INTER_AREA)
        morph(small, small, Imgproc.MORPH_CLOSE, INK_WIDTH)
        Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)
        val lab = mat()
        Imgproc.cvtColor(small, lab, Imgproc.COLOR_RGB2Lab)
        best(lab)?.map { (it.x + 0.5) * width / size.width - 0.5 to (it.y + 0.5) * height / size.height - 0.5 }
    }

    private fun best(lab: Mat): List<Point>? {
        val score = OutlineScore(lab)
        val outline = OutlineCandidates.of(lab)
            .mapNotNull { clockwise(it.map(score::inside)) }
            .distinctBy { corners -> corners.map { (it.x / SAME_CORNER).roundToInt() to (it.y / SAME_CORNER).roundToInt() } }
            .map { it to score.of(it) }
            .maxByOrNull { (_, value) -> value }
            ?.takeIf { (_, value) -> value >= MIN_SCORE }
            ?.first
        return outline?.let { score.tightened(score.tightened(it)) }
    }

    /** The [corners] clockwise from the top left, or null when they do not form a convex outline. */
    private fun clockwise(corners: List<Point>): List<Point>? {
        val middleX = corners.sumOf { it.x } / corners.size
        val middleY = corners.sumOf { it.y } / corners.size
        val sorted = corners.sortedBy { kotlin.math.atan2(it.y - middleY, it.x - middleX) }
        val first = sorted.indices.minBy { sorted[it].x + sorted[it].y }
        val ordered = List(sorted.size) { sorted[(first + it) % sorted.size] }
        val isConvex = ordered.indices.all { index ->
            val (a, b, c) = List(3) { ordered[(index + it) % ordered.size] }
            (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) > 0
        }
        return ordered.takeIf { isConvex }
    }
}
