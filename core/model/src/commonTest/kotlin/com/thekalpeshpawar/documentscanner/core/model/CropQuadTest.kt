package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import com.thekalpeshpawar.documentscanner.core.model.geometry.Corner
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.geometry.QuadError
import kotlin.test.Test

class CropQuadTest {

    private val square = listOf(p(0.1f, 0.1f), p(0.9f, 0.1f), p(0.9f, 0.9f), p(0.1f, 0.9f))

    @Test
    fun `points in any order come out in canonical order`() {
        val shuffled = listOf(square[2], square[0], square[3], square[1])
        assertThat(CropQuad.fromPoints(shuffled).successValue().corners).containsExactly(*square.toTypedArray())
    }

    @Test
    fun `a page rotated 45 degrees gets a deterministic order`() {
        val diamond = listOf(p(0f, 0.5f), p(0.5f, 1f), p(1f, 0.5f), p(0.5f, 0f))
        assertThat(CropQuad.fromPoints(diamond).successValue().corners)
            .containsExactly(p(0.5f, 0f), p(1f, 0.5f), p(0.5f, 1f), p(0f, 0.5f))
    }

    @Test
    fun `a corner count other than four is rejected`() {
        assertThat(CropQuad.fromPoints(square.take(3)).errorValue()).isEqualTo(QuadError.WRONG_CORNER_COUNT)
        assertThat(CropQuad.fromPoints(square + p(0.5f, 0.5f)).errorValue()).isEqualTo(QuadError.WRONG_CORNER_COUNT)
    }

    @Test
    fun `coordinates outside zero to one or not finite are rejected`() {
        listOf(Float.NaN, 1.0001f, -0.0001f, Float.POSITIVE_INFINITY).forEach { bad ->
            val points = listOf(p(bad, 0.1f)) + square.drop(1)
            assertThat(CropQuad.fromPoints(points).errorValue(), name = "x=$bad").isEqualTo(QuadError.OUT_OF_BOUNDS)
        }
    }

    @Test
    fun `the exact image edges are valid`() {
        assertThat(CropQuad.fromPoints(CropQuad.FULL.corners.reversed()).successValue()).isEqualTo(CropQuad.FULL)
    }

    @Test
    fun `concave, duplicated and collinear corners are rejected`() {
        val concave = listOf(p(0.1f, 0.1f), p(0.9f, 0.1f), p(0.5f, 0.3f), p(0.1f, 0.9f))
        val duplicate = listOf(p(0.1f, 0.1f), p(0.1f, 0.1f), p(0.9f, 0.9f), p(0.1f, 0.9f))
        val collinear = listOf(p(0.1f, 0.1f), p(0.5f, 0.1f), p(0.9f, 0.1f), p(0.1f, 0.9f))
        listOf(concave, duplicate, collinear).forEach { points ->
            assertThat(CropQuad.fromPoints(points).errorValue(), name = "$points").isEqualTo(QuadError.NOT_CONVEX)
        }
    }

    @Test
    fun `corners given counter-clockwise are rejected by ordered`() {
        assertThat(CropQuad.ordered(square.reversed()).errorValue()).isEqualTo(QuadError.NOT_CONVEX)
    }

    @Test
    fun `dragging a corner across its neighbour is refused and leaves the quad unchanged`() {
        val quad = CropQuad.fromPoints(square).successValue()
        assertThat(quad.withCorner(Corner.TOP_LEFT, p(0.95f, 0.1f)).errorValue()).isEqualTo(QuadError.NOT_CONVEX)
        assertThat(quad.corners).containsExactly(*square.toTypedArray())
    }

    @Test
    fun `a valid drag moves only that corner`() {
        val moved = CropQuad.fromPoints(square).successValue().withCorner(Corner.BOTTOM_RIGHT, p(0.8f, 0.95f)).successValue()
        assertThat(moved.corners).containsExactly(square[0], square[1], p(0.8f, 0.95f), square[3])
    }

    @Test
    fun `output size uses the longer of each pair of opposite edges in pixels`() {
        val trapezoid = CropQuad.ordered(listOf(p(0.2f, 0f), p(0.8f, 0f), p(1f, 1f), p(0f, 1f))).successValue()
        assertThat(trapezoid.outputSize(1000, 2000)).isEqualTo(PixelSize(1000, 2010))
    }

    @Test
    fun `a tiny quad is at least one pixel`() {
        val tiny = CropQuad.ordered(listOf(p(0f, 0f), p(0.0001f, 0f), p(0.0001f, 0.0001f), p(0f, 0.0001f))).successValue()
        assertThat(tiny.outputSize(10, 10)).isEqualTo(PixelSize(1, 1))
    }

    @Test
    fun `a non-positive image size is a programming error`() {
        assertThat(runCatching { CropQuad.FULL.outputSize(0, 100) }).isFailure()
    }
}
