package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Steps of each search for the best side; every step removes a third of the remaining range. */
private const val SEARCH_STEPS = 60

/** An upright rectangle in fractions of the page size. */
internal data class UprightRect(val left: Double, val top: Double, val right: Double, val bottom: Double)

/** The largest upright rectangle inside [quad]. */
internal fun largestRectIn(quad: CropQuad): UprightRect {
    val minX = quad.corners.minOf { it.x }.toDouble()
    val maxX = quad.corners.maxOf { it.x }.toDouble()

    fun rectBetween(left: Double, right: Double): UprightRect {
        val (leftTop, leftBottom) = verticalRange(quad, left)
        val (rightTop, rightBottom) = verticalRange(quad, right)
        return UprightRect(left, max(leftTop, rightTop), right, min(leftBottom, rightBottom))
    }

    fun bestRight(left: Double): Double = maximize(left, maxX) { score(rectBetween(left, it)) }

    val left = maximize(minX, maxX) { score(rectBetween(it, bestRight(it))) }
    return rectBetween(left, bestRight(left))
}

/** Grows with the area of [rect]; a rectangle without area is worse the more its sides have crossed. */
private fun score(rect: UprightRect): Double {
    val width = rect.right - rect.left
    val height = rect.bottom - rect.top
    return if (width > 0 && height > 0) ln(width) + ln(height) else -1e6 + min(width, 0.0) + min(height, 0.0)
}

/** Position between [from] and [to] with the highest value of [function], which must have a single peak. */
private inline fun maximize(from: Double, to: Double, function: (Double) -> Double): Double {
    var low = from
    var high = to
    repeat(SEARCH_STEPS) {
        val third = (high - low) / 3
        if (function(low + third) < function(high - third)) low += third else high -= third
    }
    return (low + high) / 2
}

/** Top and bottom of [quad] at the horizontal position [x], which lies inside it. */
private fun verticalRange(quad: CropQuad, x: Double): Pair<Double, Double> {
    var top = Double.POSITIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    fun include(start: NormalizedPoint, end: NormalizedPoint) {
        if (x < min(start.x, end.x) || x > max(start.x, end.x)) return
        val share = if (start.x == end.x) 0.0 else (x - start.x) / (end.x.toDouble() - start.x)
        val y = start.y + share * (end.y.toDouble() - start.y)
        top = min(top, y)
        bottom = max(bottom, y)
        if (start.x == end.x) {
            top = min(top, end.y.toDouble())
            bottom = max(bottom, end.y.toDouble())
        }
    }
    quad.corners.indices.forEach { include(quad.corners[it], quad.corners[(it + 1) % 4]) }
    return top to bottom
}
