package com.thekalpeshpawar.documentscanner.core.model.geometry

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Reasons a set of points is not a valid crop quad. */
enum class QuadError : Error {
    /** Not exactly four points. */
    WRONG_CORNER_COUNT,

    /** A coordinate is not finite or lies outside 0..1. */
    OUT_OF_BOUNDS,

    /** The quad is not strictly convex, for example crossed edges or three points on a line. */
    NOT_CONVEX,
}

/**
 * The four corners of a page in normalized image space, in canonical order
 * (top-left, top-right, bottom-right, bottom-left), always strictly convex.
 */
class CropQuad private constructor(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint,
) {
    /** The corners in canonical order. */
    val corners: List<NormalizedPoint> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** The position of [corner]. */
    fun corner(corner: Corner): NormalizedPoint = corners[corner.ordinal]

    /** This quad with [corner] moved to [point], or an error when the result would be invalid. */
    fun withCorner(corner: Corner, point: NormalizedPoint): Result<CropQuad, QuadError> {
        val moved = corners.toMutableList().apply { set(corner.ordinal, point) }
        return ordered(moved)
    }

    /** Pixel size of the de-skewed page: the longer of each pair of opposite edges, at least one pixel. */
    fun outputSize(imageWidth: Int, imageHeight: Int): PixelSize {
        require(imageWidth > 0 && imageHeight > 0) { "image size must be positive" }
        fun distance(a: NormalizedPoint, b: NormalizedPoint): Double =
            hypot((a.x - b.x).toDouble() * imageWidth, (a.y - b.y).toDouble() * imageHeight)
        val width = maxOf(distance(topLeft, topRight), distance(bottomLeft, bottomRight))
        val height = maxOf(distance(topLeft, bottomLeft), distance(topRight, bottomRight))
        return PixelSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))
    }

    override fun equals(other: Any?): Boolean = other is CropQuad && corners == other.corners

    override fun hashCode(): Int = corners.hashCode()

    override fun toString(): String = "CropQuad(${corners.joinToString()})"

    companion object {
        /** The whole image. */
        val FULL: CropQuad = CropQuad(
            NormalizedPoint(0f, 0f),
            NormalizedPoint(1f, 0f),
            NormalizedPoint(1f, 1f),
            NormalizedPoint(0f, 1f),
        )

        /** Builds a quad from four points in any order, putting them into canonical order. */
        fun fromPoints(points: List<NormalizedPoint>): Result<CropQuad, QuadError> {
            if (points.size != 4) return Result.Error(QuadError.WRONG_CORNER_COUNT)
            if (points.any { !it.isInBounds }) return Result.Error(QuadError.OUT_OF_BOUNDS)
            val centerX = points.sumOf { it.x.toDouble() } / 4
            val centerY = points.sumOf { it.y.toDouble() } / 4
            val clockwise = points.sortedBy { atan2(it.y - centerY, it.x - centerX) }
            val start = clockwise.indices.minWith(
                compareBy<Int>({ clockwise[it].x + clockwise[it].y }, { clockwise[it].y }),
            )
            return ordered(List(4) { clockwise[(start + it) % 4] })
        }

        /** Builds a quad from corners already given in canonical order, without reordering them. */
        fun ordered(corners: List<NormalizedPoint>): Result<CropQuad, QuadError> {
            if (corners.size != 4) return Result.Error(QuadError.WRONG_CORNER_COUNT)
            if (corners.any { !it.isInBounds }) return Result.Error(QuadError.OUT_OF_BOUNDS)
            if (!isStrictlyConvexClockwise(corners)) return Result.Error(QuadError.NOT_CONVEX)
            return Result.Success(CropQuad(corners[0], corners[1], corners[2], corners[3]))
        }

        private fun isStrictlyConvexClockwise(corners: List<NormalizedPoint>): Boolean =
            corners.indices.all { index ->
                val a = corners[index]
                val b = corners[(index + 1) % 4]
                val c = corners[(index + 2) % 4]
                val cross = (b.x - a.x).toDouble() * (c.y - b.y) - (b.y - a.y).toDouble() * (c.x - b.x)
                cross > 0.0
            }
    }
}
