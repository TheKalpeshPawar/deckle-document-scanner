package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** An image whose pixels are the opaque RGB colours that [color] returns, for example `0xFF0000`. */
expect fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage

/** RGB colour of one pixel. */
expect fun DecodedImage.colorAt(x: Int, y: Int): Int

/** A drawn photo of a printed page on a table; brightness values run from 0 to 255. */
class TestScene(
    /** Corners of the page in clockwise order from the top left, as fractions of the image; they may lie outside of it. */
    val corners: List<NormalizedPoint>,
    val width: Int = 1600,
    val height: Int = 1200,
    val paper: Int = 225,
    val table: Int = 70,
    /** Largest random change of each pixel. */
    val noise: Int = 6,
    /** Brightness difference between the stripes of a wooden table. */
    val grain: Int = 0,
    /** Share of the light lost from the left to the right side. */
    val shadow: Double = 0.0,
    /** True when a printed table with a thick frame fills most of the page. */
    val hasPrintedFrame: Boolean = false,
    /** True when lines run across the whole page, as in a notebook. */
    val isRuled: Boolean = false,
    /** True when a finger covers a part of the left edge. */
    val hasFinger: Boolean = false,
    /** Distance in pixels by which the middle of the left and right side is bent to the right, as on an open notebook. */
    val bend: Int = 0,
    /** Colour added to the table, for example `0x000028` for a bluish one of the same brightness. */
    val tableTint: Int = 0,
) {
    fun draw(): DecodedImage = imageOf(width, height) { x, y ->
        gray(brightnessAt(x, y)) + if (tableTint != 0 && isOnTable(x.toDouble(), y.toDouble())) tableTint else 0
    }

    private fun isOnTable(x: Double, y: Double) = distancesInside(x, y).min() < 0

    /** Distances from the top, right, bottom and left side of the page. */
    private fun distancesInside(x: Double, y: Double): List<Double> {
        val down = (y / height - corners[0].y) / (corners[3].y - corners[0].y)
        val shift = if (bend == 0) 0.0 else bend * sin(down.coerceIn(0.0, 1.0) * PI)
        return corners.indices.map { side -> distanceInside(side, x - shift, y) }
    }

    private fun brightnessAt(x: Int, y: Int): Int {
        val light = 1 - shadow * x / width
        return (surfaceAt(x.toDouble(), y.toDouble()) * light).toInt() + noiseAt(x, y, noise)
    }

    private fun surfaceAt(x: Double, y: Double): Int {
        if (hasFinger && isOnFinger(x, y)) return 150
        val (top, right, bottom, left) = distancesInside(x, y)
        if (minOf(top, right, bottom, left) < 0) return table + (grain * sin(y / 9 + sin(x / 150))).toInt()
        val across = left / (left + right)
        val down = top / (top + bottom)
        return when {
            isInk(across, down) -> 40
            isRuled && down * 25 % 1 < 0.08 -> 110
            else -> paper
        }
    }

    private fun isInk(across: Double, down: Double): Boolean {
        if (hasPrintedFrame) {
            val inset = minOf(across, down, 1 - across, 1 - down)
            if (inset in 0.08..0.09) return true
        }
        if (across !in 0.12..0.88 || down !in 0.12..0.88) return false
        val isStroke = (across * 400).toInt() % 3 == 0
        return isStroke && (down * 60).toInt() % 2 == 0 && noiseAt((across * 90).toInt(), (down * 60).toInt(), 10) > -4
    }

    private fun isOnFinger(x: Double, y: Double): Boolean {
        val middleX = (corners[0].x + corners[3].x) / 2 * width
        val middleY = (corners[0].y + corners[3].y) / 2 * height
        return x < middleX + 40 && abs(y - middleY) < 45
    }

    /** Distance in pixels from the side that starts at corner [side]; it is negative outside the page. */
    private fun distanceInside(side: Int, x: Double, y: Double): Double {
        val start = corners[side]
        val end = corners[(side + 1) % 4]
        val sideX = (end.x - start.x).toDouble() * width
        val sideY = (end.y - start.y).toDouble() * height
        return (sideX * (y - start.y * height) - sideY * (x - start.x * width)) / hypot(sideX, sideY)
    }
}

/** The RGB colour of a gray tone, limited to 0..255. */
fun gray(brightness: Int): Int = brightness.coerceIn(0, 255) * 0x010101

/** A repeatable random number from -[range] to [range] for one pixel. */
fun noiseAt(x: Int, y: Int, range: Int): Int {
    var hash = x * 374761393 + y * 668265263
    hash = (hash xor (hash ushr 13)) * 1274126177
    return ((hash xor (hash ushr 16)) and 0x7FFFFFFF) % (2 * range + 1) - range
}
