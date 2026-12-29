package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Collects four-sided outlines that may be the document in an image. */
internal object OutlineCandidates {
    /** Lower and upper Canny thresholds, from clear edges to faint ones. */
    private val EDGE_THRESHOLDS = listOf(60.0 to 160.0, 25.0 to 75.0, 10.0 to 30.0)

    /** Smallest difference between the values of a channel that is searched. */
    private const val MIN_CHANNEL_RANGE = 12.0

    /** Smallest share of the image that a document covers. */
    private const val MIN_AREA = 0.1

    /** Allowed deviations of the four-sided outline, as shares of its perimeter. */
    private val TOLERANCES = listOf(0.01, 0.02, 0.03, 0.05, 0.08)

    /** Most corners of an outline that is reduced to four, for example of a page with a folded corner. */
    private const val MAX_CORNERS = 7

    /** Margin around the area that may contain the document, as a share of the image. */
    private const val SURROUNDINGS = 0.03

    /** Rounds in which the document is separated from its surroundings by colour. */
    private const val SEPARATION_ROUNDS = 4

    /** Lines kept for each direction. */
    private const val LINES = 8

    /** Difference in pixels, added up over both ends, below which two lines are the same edge. */
    private const val SAME_LINE = 16.0

    /** Distance in pixels up to which a corner may lie outside the image. */
    private const val OUTSIDE = 6.0

    /** All outlines found in the image [lab] in Lab colours. */
    fun of(lab: Mat): List<List<Point>> = withMats { mat ->
        val channels = mutableListOf<Mat>()
        try {
            Core.split(lab, channels)
            val searched = channels.filter { channel -> Core.minMaxLoc(channel).let { it.maxVal - it.minVal > MIN_CHANNEL_RANGE } }
            val fromAreas = searched.flatMap { channel ->
                val fromEdges = EDGE_THRESHOLDS.flatMap { (low, high) ->
                    val edges = mat()
                    Imgproc.Canny(channel, edges, low, high)
                    morph(edges, edges, Imgproc.MORPH_DILATE, 3.0)
                    outlines(edges)
                }
                val bright = mat()
                Imgproc.threshold(channel, bright, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
                val dark = mat()
                Core.bitwise_not(bright, dark)
                fromEdges + outlines(bright) + outlines(dark)
            }
            fromAreas + (if (searched.isEmpty()) emptyList() else separated(lab)) + fromLines(searched, lab.cols(), lab.rows())
        } finally {
            channels.forEach { it.release() }
        }
    }

    /** Outlines of the area whose colours differ from those along the image border. */
    private fun separated(lab: Mat): List<List<Point>> = withMats { mat ->
        val small = mat()
        Imgproc.resize(lab, small, Size(), 0.5, 0.5, Imgproc.INTER_AREA)
        val marginX = (small.cols() * SURROUNDINGS).toInt().coerceAtLeast(1)
        val marginY = (small.rows() * SURROUNDINGS).toInt().coerceAtLeast(1)
        val area = Rect(marginX, marginY, small.cols() - 2 * marginX, small.rows() - 2 * marginY)
        if (area.width < 8 || area.height < 8) return@withMats emptyList()
        val parts = mat()
        Core.setRNGSeed(1)
        Imgproc.grabCut(small, parts, area, mat(), mat(), SEPARATION_ROUNDS, Imgproc.GC_INIT_WITH_RECT)
        val certain = mat()
        val probable = mat()
        Core.compare(parts, Scalar(Imgproc.GC_FGD.toDouble()), certain, Core.CMP_EQ)
        Core.compare(parts, Scalar(Imgproc.GC_PR_FGD.toDouble()), probable, Core.CMP_EQ)
        Core.bitwise_or(certain, probable, certain)
        morph(certain, certain, Imgproc.MORPH_OPEN, 7.0)
        val full = mat()
        Imgproc.resize(certain, full, lab.size(), 0.0, 0.0, Imgproc.INTER_NEAREST)
        outlines(full)
    }

    /** Four-sided outlines around the large areas of [mask]. */
    private fun outlines(mask: Mat): List<List<Point>> {
        val contours = mutableListOf<MatOfPoint>()
        val hierarchy = Mat()
        try {
            Imgproc.findContours(mask, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            return contours.filter { Imgproc.boundingRect(it).area() >= mask.total() * MIN_AREA }.flatMap(::fourSided)
        } finally {
            contours.forEach { it.release() }
            hierarchy.release()
        }
    }

    private fun fourSided(contour: MatOfPoint): List<List<Point>> {
        val hullIndices = MatOfInt()
        val hull = MatOfPoint2f()
        val simplified = MatOfPoint2f()
        try {
            Imgproc.convexHull(contour, hullIndices)
            val points = contour.toArray()
            hull.fromList(hullIndices.toArray().map { points[it] })
            val perimeter = Imgproc.arcLength(hull, true)
            val found = mutableListOf<List<Point>>()
            for (tolerance in TOLERANCES) {
                Imgproc.approxPolyDP(hull, simplified, tolerance * perimeter, true)
                val corners = simplified.toList()
                if (corners.size in 5..MAX_CORNERS) reduced(corners)?.let { found += it }
                if (corners.size == 4) found += corners
                if (corners.size <= 4) break
            }
            val box = Array(4) { Point() }
            Imgproc.minAreaRect(hull).points(box)
            return found.plusElement(box.toList())
        } finally {
            listOf(hullIndices, hull, simplified).forEach { it.release() }
        }
    }

    /** Extends the neighbours of short sides of the outline [corners] until four sides are left, adding as little area as possible. */
    private fun reduced(corners: List<Point>): List<Point>? {
        var outline = corners
        while (outline.size > 4) {
            val count = outline.size
            outline = outline.indices.mapNotNull { index ->
                val start = outline[index]
                val end = outline[(index + 1) % count]
                val corner = crossingBeyond(outline[(index + count - 1) % count], start, end, outline[(index + 2) % count])
                corner?.let {
                    val added = abs((end.x - start.x) * (it.y - start.y) - (end.y - start.y) * (it.x - start.x)) / 2
                    val shorter = outline.toMutableList().apply { this[index] = it }.filterIndexed { other, _ -> other != (index + 1) % count }
                    added to shorter
                }
            }.minByOrNull { (added, _) -> added }?.second ?: return null
        }
        return outline
    }

    /** Where the line from [before] through [start] meets the line from [after] through [end], beyond both. */
    private fun crossingBeyond(before: Point, start: Point, end: Point, after: Point): Point? {
        val firstX = start.x - before.x
        val firstY = start.y - before.y
        val secondX = end.x - after.x
        val secondY = end.y - after.y
        val turn = firstX * secondY - firstY * secondX
        if (abs(turn) < 1e-6) return null
        val along = ((after.x - before.x) * secondY - (after.y - before.y) * secondX) / turn
        return if (along < 1) null else Point(before.x + along * firstX, before.y + along * firstY)
    }

    /** Outlines between long straight edges and the borders of the image. */
    private fun fromLines(channels: List<Mat>, width: Int, height: Int): List<List<Point>> {
        val segments = channels.flatMap { segments(it, 0.22 * minOf(width, height)) }
        val (upright, level) = segments.partition { (x1, y1, x2, y2) -> abs(y2 - y1) > abs(x2 - x1) }
        val across = strongest(upright.map { (x1, y1, x2, y2) -> Line.through(y1, x1, y2, x2) }, height) +
            Line(0.0, 0.0) + Line(width - 1.0, 0.0)
        val down = strongest(level.map { (x1, y1, x2, y2) -> Line.through(x1, y1, x2, y2) }, width) +
            Line(0.0, 0.0) + Line(height - 1.0, 0.0)
        val insideX = -OUTSIDE..width + OUTSIDE - 1
        val insideY = -OUTSIDE..height + OUTSIDE - 1
        return pairs(across).flatMap { (left, right) ->
            pairs(down).mapNotNull { (top, bottom) ->
                listOf(crossing(left, top), crossing(right, top), crossing(right, bottom), crossing(left, bottom))
                    .takeIf { corners -> corners.all { it.x in insideX && it.y in insideY } }
            }
        }
    }

    private fun segments(channel: Mat, minLength: Double): List<DoubleArray> = withMats { mat ->
        val edges = mat()
        val lines = mat()
        Imgproc.Canny(channel, edges, 20.0, 60.0)
        Imgproc.HoughLinesP(edges, lines, 1.0, PI / 360, 45, minLength, 20.0)
        List(lines.rows()) { row ->
            val line = IntArray(4).also { if (lines.type() == CvType.CV_32SC4) lines.get(row, 0, it) }
            DoubleArray(4) { line[it].toDouble() }
        }
    }

    /** The longest of [lines] across an image of [size] pixels, leaving out those that follow a longer one. */
    private fun strongest(lines: List<Line>, size: Int): List<Line> {
        val kept = mutableListOf<Line>()
        for (line in lines.sortedByDescending { it.length }) {
            if (kept.size == LINES) break
            if (kept.all { abs(it.start - line.start) + abs(it.at(size) - line.at(size)) > SAME_LINE }) kept += line
        }
        return kept
    }

    private fun <T> pairs(items: List<T>): List<Pair<T, T>> =
        items.flatMapIndexed { index, item -> items.drop(index + 1).map { item to it } }

    private fun crossing(upright: Line, level: Line): Point {
        val x = (upright.start + upright.slope * level.start) / (1 - upright.slope * level.slope)
        return Point(x, level.start + level.slope * x)
    }

    /** A line across the image: an x for each y when upright, a y for each x otherwise. */
    private class Line(
        /** Position at the start of the other axis. */
        val start: Double,
        val slope: Double,
        /** Length in pixels of the edge that was found. */
        val length: Double = 0.0,
    ) {
        fun at(along: Int): Double = start + slope * along

        companion object {
            fun through(along1: Double, position1: Double, along2: Double, position2: Double): Line {
                val slope = (position2 - position1) / (along2 - along1)
                return Line(position1 - slope * along1, slope, hypot(along2 - along1, position2 - position1))
            }
        }
    }
}
