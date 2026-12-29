package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A perspective transform of points in a plane; [values] is its 3 by 3 matrix, row by row. */
internal class Homography(val values: DoubleArray) {
    /** The transform that applies [first] and then this one. */
    operator fun times(first: Homography): Homography = Homography(
        DoubleArray(9) { index -> (0..2).sumOf { values[index / 3 * 3 + it] * first.values[it * 3 + index % 3] } },
    )

    fun inverse(): Homography {
        val (a, b, c, d, e) = values
        val (f, g, h, i) = values.drop(5)
        val determinant = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        val cofactors = doubleArrayOf(
            e * i - f * h, c * h - b * i, b * f - c * e,
            f * g - d * i, a * i - c * g, c * d - a * f,
            d * h - e * g, b * g - a * h, a * e - b * d,
        )
        return Homography(DoubleArray(9) { cofactors[it] / determinant })
    }

    /** Position to which the point at [x] and [y] moves. */
    fun map(x: Double, y: Double): Pair<Double, Double> {
        val scale = values[6] * x + values[7] * y + values[8]
        return (values[0] * x + values[1] * y + values[2]) / scale to (values[3] * x + values[4] * y + values[5]) / scale
    }

    companion object {
        fun translation(x: Double, y: Double): Homography = affine(1.0, 0.0, x, 0.0, 1.0, y)

        fun scaling(x: Double, y: Double): Homography = affine(x, 0.0, 0.0, 0.0, y, 0.0)

        /** Clockwise rotation around the origin. */
        fun rotation(degrees: Double): Homography {
            val radians = degrees * PI / 180
            return affine(cos(radians), -sin(radians), 0.0, sin(radians), cos(radians), 0.0)
        }

        /** Moves (x, y) to ([a] x + [b] y + [c], [d] x + [e] y + [f]). */
        fun affine(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double): Homography =
            Homography(doubleArrayOf(a, b, c, d, e, f, 0.0, 0.0, 1.0))

        /** Moves the corners of the square from 0 to 1 to the corners of [quad]. */
        fun fromUnitSquare(quad: CropQuad): Homography {
            val x = quad.corners.map { it.x.toDouble() }
            val y = quad.corners.map { it.y.toDouble() }
            val rightX = x[1] - x[2]
            val rightY = y[1] - y[2]
            val bottomX = x[3] - x[2]
            val bottomY = y[3] - y[2]
            val skewX = x[0] - x[1] + x[2] - x[3]
            val skewY = y[0] - y[1] + y[2] - y[3]
            val determinant = rightX * bottomY - bottomX * rightY
            val g = (skewX * bottomY - bottomX * skewY) / determinant
            val h = (rightX * skewY - skewX * rightY) / determinant
            return Homography(
                doubleArrayOf(
                    x[1] - x[0] + g * x[1], x[3] - x[0] + h * x[3], x[0],
                    y[1] - y[0] + g * y[1], y[3] - y[0] + h * y[3], y[0],
                    g, h, 1.0,
                ),
            )
        }
    }
}
