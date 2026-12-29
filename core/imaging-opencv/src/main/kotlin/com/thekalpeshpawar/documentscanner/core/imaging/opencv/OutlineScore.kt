package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.imgproc.Imgproc

/** Judges how well an outline fits a sheet of paper in the image [lab] in Lab colours. */
internal class OutlineScore(lab: Mat) {
    private val width = lab.cols()
    private val height = lab.rows()
    private val values = ByteArray(width * height * 3).also { lab.get(0, 0, it) }

    /** The point of the image that is closest to [point]. */
    fun inside(point: Point): Point = Point(point.x.coerceIn(0.0, width - 1.0), point.y.coerceIn(0.0, height - 1.0))

    /** Score of the outline [corners], which run clockwise; about 1 for a clear page and -1 when it is none. */
    fun of(corners: List<Point>): Double {
        val area = area(corners)
        if (area < MIN_AREA) return NONE
        val sides = sides(corners) ?: return NONE
        val visible = sides.filterNotNull()
        if (visible.isEmpty() || visible.any { it.strength < MIN_SIDE_STRENGTH }) return NONE
        val strength = sides.sumOf { it?.strength ?: BORDER_STRENGTH } / sides.size
        val skew = maxOf(0.0, corners.indices.maxOf { abs(angle(corners, it) - 90) } - 25) / 60
        val colors = maxOf(0.0, colorSpread(visible) - 14) / 60
        val content = maxOf(0.0, 0.92 - paperShare(corners)) * 1.2
        return strength - skew - colors - content + 0.15 * minOf(area, 0.8)
    }

    /** The outline [corners] with its sides moved onto the edges they are close to. */
    fun tightened(corners: List<Point>): List<Point> {
        val sides = sides(corners) ?: return corners
        val lines = sides.mapIndexed { index, side ->
            val start = corners[index]
            val end = corners[(index + 1) % 4]
            side?.edge?.takeIf { it.size >= MIN_EDGE_POINTS }?.let(::lineThrough) ?: doubleArrayOf(end.x - start.x, end.y - start.y, start.x, start.y)
        }
        val moved = lines.indices.map { inside(crossing(lines[(it + 3) % 4], lines[it]) ?: return corners) }
        val isClose = moved.zip(corners).all { (new, old) -> maxOf(abs(new.x - old.x), abs(new.y - old.y)) < MAX_MOVE }
        return if (isClose && of(moved) >= of(corners) - 0.05) moved else corners
    }

    /** What was measured along one side of an outline. */
    private class Side(
        /** Share of the side, from 0 to 1, along which the colours change. */
        val strength: Double,
        /** Typical colour just inside the side. */
        val color: DoubleArray,
        /** Points on the edge that the side follows. */
        val edge: List<Point>,
    )

    /** The measured sides, with null for a side on the image border, or null when a side is too short. */
    private fun sides(corners: List<Point>): List<Side?>? = corners.indices.map { index ->
        val start = corners[index]
        val end = corners[(index + 1) % 4]
        if (hypot(end.x - start.x, end.y - start.y) < MIN_SIDE) return null
        if (isOnBorder(start, end)) null else measure(start, end)
    }

    private fun isOnBorder(start: Point, end: Point): Boolean {
        fun touches(position: Double, size: Int) = position < 4 || position > size - 5
        val isUpright = touches(start.x, width) && touches(end.x, width) && abs(start.x - end.x) < 10
        return isUpright || touches(start.y, height) && touches(end.y, height) && abs(start.y - end.y) < 10
    }

    private fun measure(start: Point, end: Point): Side {
        val length = hypot(end.x - start.x, end.y - start.y)
        val inwardX = -(end.y - start.y) / length
        val inwardY = (end.x - start.x) / length
        val changes = DoubleArray(SAMPLES)
        val offsets = DoubleArray(SAMPLES)
        val atOffset = DoubleArray(OFFSETS.size)
        fun position(sample: Int) = (sample + 0.5) / SAMPLES
        fun pointAt(sample: Int, offset: Double) = Point(
            start.x + (end.x - start.x) * position(sample) + inwardX * offset,
            start.y + (end.y - start.y) * position(sample) + inwardY * offset,
        )
        for (sample in 0 until SAMPLES) {
            OFFSETS.forEachIndexed { index, offset ->
                atOffset[index] = difference(indexOf(pointAt(sample, offset + REACH)), indexOf(pointAt(sample, offset - REACH)))
            }
            changes[sample] = atOffset.max()
            offsets[sample] = OFFSETS.filterIndexed { index, _ -> atOffset[index] >= 0.85 * changes[sample] }.average()
        }
        val course = curve(offsets, changes)
        val followed = (0 until SAMPLES).filter { abs(offsets[it] - course(position(it))) <= 3 }
        val inner = List(SAMPLES) { inside(pointAt(it, offsets[it] + REACH)) }.map { indexOf(it)!! }
        return Side(
            strength = followed.sumOf { ((changes[it] - 4) / 8).coerceIn(0.0, 1.0) } / SAMPLES,
            color = DoubleArray(3) { channel -> median(inner.map { value(it, channel) }) },
            edge = followed.filter { changes[it] > 8 }.map { pointAt(it, offsets[it]) },
        )
    }

    /** The slightly bent line, as an offset for each position from 0 to 1, that follows [offsets] where the [changes] are clear. */
    private fun curve(offsets: DoubleArray, changes: DoubleArray): (Double) -> Double {
        val rows = Array(3) { DoubleArray(4) }
        for (sample in offsets.indices) {
            val position = (sample + 0.5) / offsets.size
            val weight = (minOf(changes[sample], 20.0) + 0.1).let { it * it }
            val powers = doubleArrayOf(1.0, position, position * position)
            for (row in 0..2) {
                for (column in 0..2) rows[row][column] += weight * powers[row] * powers[column]
                rows[row][3] += weight * powers[row] * offsets[sample]
            }
        }
        for (pivot in 0..2) {
            for (row in 0..2) {
                if (row == pivot) continue
                val factor = rows[row][pivot] / rows[pivot][pivot]
                for (column in pivot..3) rows[row][column] -= factor * rows[pivot][column]
            }
        }
        val (constant, linear, square) = List(3) { rows[it][3] / rows[it][it] }
        return { constant + it * (linear + it * square) }
    }

    /** Largest difference between the colour inside a side and the usual one. */
    private fun colorSpread(sides: List<Side>): Double = (0..2).maxOf { channel ->
        val usual = median(sides.map { it.color[channel] })
        sides.maxOf { abs(it.color[channel] - usual) } * if (channel == 0) 0.4 else 1.0
    }

    /** Share of the area inside [corners] that has the colour of the paper. */
    private fun paperShare(corners: List<Point>): Double {
        val (a, b, c, d) = corners
        val points = List(GRID * GRID) {
            val x = (it % GRID + 0.5) / GRID
            val y = (it / GRID + 0.5) / GRID
            fun mix(a: Double, b: Double, c: Double, d: Double) = (a * (1 - x) + b * x) * (1 - y) + (d * (1 - x) + c * x) * y
            indexOf(inside(Point(mix(a.x, b.x, c.x, d.x), mix(a.y, b.y, c.y, d.y))))!!
        }
        val paper = List(3) { channel -> median(points.map { value(it, channel) }) }
        return points.count { point -> PAPER_RANGE.withIndex().all { (channel, range) -> abs(value(point, channel) - paper[channel]) < range } }
            .toDouble() / points.size
    }

    private fun area(corners: List<Point>): Double = corners.indices.sumOf {
        val next = corners[(it + 1) % corners.size]
        corners[it].x * next.y - next.x * corners[it].y
    } / 2 / (width * height)

    /** Angle in degrees at the corner [index]. */
    private fun angle(corners: List<Point>, index: Int): Double {
        val corner = corners[index]
        val before = corners[(index + 3) % 4]
        val after = corners[(index + 1) % 4]
        val dot = (before.x - corner.x) * (after.x - corner.x) + (before.y - corner.y) * (after.y - corner.y)
        val lengths = hypot(before.x - corner.x, before.y - corner.y) * hypot(after.x - corner.x, after.y - corner.y)
        return acos((dot / lengths).coerceIn(-1.0, 1.0)) * 180 / PI
    }

    /** Position in [values] of the pixel at [point], or null outside the image. */
    private fun indexOf(point: Point): Int? {
        val x = point.x.roundToInt()
        val y = point.y.roundToInt()
        return if (x < 0 || y < 0 || x >= width || y >= height) null else (y * width + x) * 3
    }

    private fun value(index: Int, channel: Int): Double = (values[index + channel].toInt() and 0xFF).toDouble()

    private fun difference(one: Int?, other: Int?): Double {
        if (one == null || other == null) return 0.0
        val light = (value(one, 0) - value(other, 0)) * 0.8
        val a = (value(one, 1) - value(other, 1)) * 1.5
        val b = (value(one, 2) - value(other, 2)) * 1.5
        return sqrt(light * light + a * a + b * b)
    }

    private fun median(numbers: List<Double>): Double {
        val sorted = numbers.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }

    /** The straight line through [points] as direction and position. */
    private fun lineThrough(points: List<Point>): DoubleArray = withMats { mat ->
        val line = mat()
        val cloud = MatOfPoint2f(*points.toTypedArray())
        Imgproc.fitLine(cloud, line, Imgproc.DIST_HUBER, 0.0, 0.01, 0.01)
        cloud.release()
        DoubleArray(4) { line.get(it, 0)[0] }
    }

    private fun crossing(first: DoubleArray, second: DoubleArray): Point? {
        val turn = first[0] * second[1] - first[1] * second[0]
        if (abs(turn) < 1e-6) return null
        val along = ((second[2] - first[2]) * second[1] - (second[3] - first[3]) * second[0]) / turn
        return Point(first[2] + along * first[0], first[3] + along * first[1])
    }

    private companion object {
        /** Score of an outline that cannot be a page. */
        const val NONE = -1.0

        /** Smallest share of the image that a document covers. */
        const val MIN_AREA = 0.1

        /** Shortest side in pixels. */
        const val MIN_SIDE = 60.0

        /** Smallest strength of each side inside the image. */
        const val MIN_SIDE_STRENGTH = 0.3

        /** Strength given to a side on the image border. */
        const val BORDER_STRENGTH = 0.36

        /** Points measured on each side. */
        const val SAMPLES = 40

        /** Distances in pixels from a side at which its edge is searched. */
        val OFFSETS = List(10) { -9.0 + 2 * it }

        /** Distance in pixels from an edge at which the colours are compared. */
        const val REACH = 7.0

        /** Points of an edge that are needed to move a side. */
        const val MIN_EDGE_POINTS = 12

        /** Largest distance in pixels by which a corner is moved. */
        const val MAX_MOVE = 25.0

        /** Rows and columns of points that are compared inside an outline. */
        const val GRID = 14

        /** Largest difference to the paper in each channel. */
        val PAPER_RANGE = listOf(40.0, 9.0, 11.0)
    }
}
