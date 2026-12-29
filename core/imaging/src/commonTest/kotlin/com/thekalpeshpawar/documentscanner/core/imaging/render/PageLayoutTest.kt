package com.thekalpeshpawar.documentscanner.core.imaging.render

import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.math.abs
import kotlin.test.Test

class PageLayoutTest {
    private val photo = PixelSize(1600, 1200)
    private val tilted = quadOf(0.3f, 0.12f, 0.8f, 0.25f, 0.68f, 0.9f, 0.18f, 0.75f)

    @Test
    fun cornersOfTheQuadBecomeCornersOfThePage() {
        val layout = pageLayout(photo, tilted, PageTransform())
        val toPage = layout.pixelTransform(photo, layout.size)
        val corners = listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
        tilted.corners.zip(corners).forEach { (corner, expected) ->
            val (x, y) = toPage.map(corner.x * 1600.0 - 0.5, corner.y * 1200.0 - 0.5)
            assertThat(x, "x of $corner").isCloseTo(expected.first * layout.size.width - 0.5, 1e-6)
            assertThat(y, "y of $corner").isCloseTo(expected.second * layout.size.height - 0.5, 1e-6)
        }
    }

    @Test
    fun inverseUndoesAPerspectiveTransform() {
        val transform = Homography.fromUnitSquare(tilted)
        val (x, y) = transform.map(0.37, 0.81)
        val (backX, backY) = transform.inverse().map(x, y)
        assertThat(backX).isCloseTo(0.37, 1e-9)
        assertThat(backY).isCloseTo(0.81, 1e-9)
    }

    @Test
    fun everyCombinationShowsOnlyThePage() {
        allTransforms().forEach { transform ->
            listOf(CropQuad.FULL, tilted).forEach { quad ->
                val layout = pageLayout(photo, quad, transform)
                val toImage = layout.pixelTransform(photo, layout.size).inverse()
                val toQuad = Homography.fromUnitSquare(quad).inverse()
                val right = layout.size.width - 1.0
                val bottom = layout.size.height - 1.0
                listOf(0.0 to 0.0, right to 0.0, right to bottom, 0.0 to bottom).forEach { (x, y) ->
                    val (imageX, imageY) = toImage.map(x, y)
                    val (across, down) = toQuad.map((imageX + 0.5) / 1600, (imageY + 0.5) / 1200)
                    assertThat(across, "$transform across at $x, $y").isBetween(-1e-3, 1.001)
                    assertThat(down, "$transform down at $x, $y").isBetween(-1e-3, 1.001)
                }
            }
        }
    }

    @Test
    fun quarterTurnSwapsTheSizeAfterFineRotation() {
        val straightened = PageTransform(fineRotation = fine(7f))
        val upright = pageLayout(photo, CropQuad.FULL, straightened).size
        val turned = pageLayout(photo, CropQuad.FULL, straightened.copy(rotation = Rotation.CLOCKWISE_90)).size
        assertThat(turned).isEqualTo(PixelSize(upright.height, upright.width))
    }

    @Test
    fun positiveFineRotationTurnsClockwise() {
        val layout = pageLayout(photo, CropQuad.FULL, PageTransform(fineRotation = fine(10f)))
        val (_, middleY) = layout.pixelTransform(photo, layout.size).map(799.5, 599.5)
        val (_, rightY) = layout.pixelTransform(photo, layout.size).map(1099.5, 599.5)
        assertThat(rightY).isGreaterThan(middleY)
    }

    @Test
    fun largestRectangleOfATrapezoidIsFound() {
        val rect = largestRectIn(quadOf(0.2f, 0f, 0.8f, 0f, 1f, 1f, 0f, 1f))
        assertThat(rect.left).isCloseTo(0.2, 1e-3)
        assertThat(rect.right).isCloseTo(0.8, 1e-3)
        assertThat(rect.top).isCloseTo(0.0, 1e-3)
        assertThat(rect.bottom).isCloseTo(1.0, 1e-3)
    }

    @Test
    fun largestRectangleMatchesASearchOfAllPositions() {
        listOf(
            tilted,
            quadOf(0f, 0f, 1f, 0.3f, 1f, 0.7f, 0f, 1f),
            quadOf(0f, 0f, 1f, 0f, 0.6f, 0.5f, 0f, 1f),
            quadOf(0.5f, 0f, 1f, 0.5f, 0.5f, 1f, 0f, 0.5f),
            quadOf(0f, 0f, 1f, 0.05f, 0.9f, 1f, 0.02f, 0.93f),
        ).forEach { quad ->
            val rect = largestRectIn(quad)
            val area = (rect.right - rect.left) * (rect.bottom - rect.top)
            assertThat(abs(area - searchedArea(quad)), "area difference for $quad").isLessThan(0.02)
            listOf(rect.left to rect.top, rect.right to rect.top, rect.right to rect.bottom, rect.left to rect.bottom).forEach { (x, y) ->
                assertThat(quad.contains(x, y), "$quad contains $x, $y").isEqualTo(true)
            }
        }
    }

    @Test
    fun smallCopyKeepsTheShapeAndNeverGrows() {
        val layout = pageLayout(photo, CropQuad.FULL, PageTransform())
        assertThat(layout.sizeWithin(400)).isEqualTo(PixelSize(400, 300))
        assertThat(layout.sizeWithin(5000)).isEqualTo(photo)
        assertThat(pageLayout(PixelSize(5000, 1), CropQuad.FULL, PageTransform()).sizeWithin(100)).isEqualTo(PixelSize(100, 1))
    }

    @Test
    fun strongKeystoneOfASinglePixelKeepsOnePixel() {
        val transform = PageTransform(Keystone(quadOf(0.4f, 0.4f, 0.6f, 0.45f, 0.55f, 0.6f, 0.4f, 0.5f)), fine(15f))
        assertThat(pageLayout(PixelSize(1, 1), CropQuad.FULL, transform).size).isEqualTo(PixelSize(1, 1))
    }

    /** Area of the largest rectangle with sides on a grid of 40 by 40 lines. */
    private fun searchedArea(quad: CropQuad): Double {
        val lines = (0..40).map { it / 40.0 }
        return lines.maxOf { left ->
            lines.filter { it > left }.maxOfOrNull { right ->
                val inside = lines.filter { quad.contains(left, it) && quad.contains(right, it) }
                if (inside.isEmpty()) 0.0 else (right - left) * (inside.last() - inside.first())
            } ?: 0.0
        }
    }

    private fun CropQuad.contains(x: Double, y: Double): Boolean = corners.indices.all { index ->
        val a = corners[index]
        val b = corners[(index + 1) % 4]
        (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) > -1e-6
    }
}
