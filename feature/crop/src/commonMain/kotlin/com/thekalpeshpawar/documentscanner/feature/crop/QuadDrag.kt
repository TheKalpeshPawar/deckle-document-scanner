package com.thekalpeshpawar.documentscanner.feature.crop

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.geometry.Corner
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import kotlin.math.hypot

/** Shortest side of a crop, as a fraction of the photo size. */
private const val MIN_SIDE = 0.02f

/** A mark that the user drags; an edge moves both of its [corners]. */
enum class CropHandleId(val corners: List<Corner>) {
    TOP_LEFT(listOf(Corner.TOP_LEFT)),
    TOP_RIGHT(listOf(Corner.TOP_RIGHT)),
    BOTTOM_RIGHT(listOf(Corner.BOTTOM_RIGHT)),
    BOTTOM_LEFT(listOf(Corner.BOTTOM_LEFT)),
    TOP(listOf(Corner.TOP_LEFT, Corner.TOP_RIGHT)),
    RIGHT(listOf(Corner.TOP_RIGHT, Corner.BOTTOM_RIGHT)),
    BOTTOM(listOf(Corner.BOTTOM_RIGHT, Corner.BOTTOM_LEFT)),
    LEFT(listOf(Corner.BOTTOM_LEFT, Corner.TOP_LEFT)),
    ;

    val isCorner: Boolean get() = corners.size == 1
}

/** The position of [handle] in the photo: a corner, or the middle of an edge. */
fun CropQuad.position(handle: CropHandleId): NormalizedPoint {
    val points = handle.corners.map { corner(it) }
    return NormalizedPoint(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
}

/**
 * This quad with [handle] moved by [dx] and [dy], as fractions of the photo size, but not beyond the photo.
 * It is null when the corners would no longer form a page.
 */
fun CropQuad.moved(handle: CropHandleId, dx: Float, dy: Float): CropQuad? {
    val points = handle.corners.map { corner(it) }
    val allowedX = dx.coerceIn(-points.minOf { it.x }, 1 - points.maxOf { it.x })
    val allowedY = dy.coerceIn(-points.minOf { it.y }, 1 - points.maxOf { it.y })
    val moved = corners.mapIndexed { index, point ->
        if (handle.corners.none { it.ordinal == index }) point
        else NormalizedPoint((point.x + allowedX).coerceIn(0f, 1f), (point.y + allowedY).coerceIn(0f, 1f))
    }
    return CropQuad.ordered(moved).getOrNull()?.takeIf { it.shortestSide() >= MIN_SIDE }
}

private fun CropQuad.shortestSide(): Float =
    corners.indices.minOf { index ->
        val next = corners[(index + 1) % corners.size]
        hypot(corners[index].x - next.x, corners[index].y - next.y)
    }
