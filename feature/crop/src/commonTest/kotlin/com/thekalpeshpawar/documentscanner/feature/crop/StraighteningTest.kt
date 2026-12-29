package com.thekalpeshpawar.documentscanner.feature.crop

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageGeometry
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import kotlin.math.hypot
import kotlin.test.Test

class StraighteningTest {
    private fun geometry(transform: PageTransform) = PageGeometry.of(PixelSize(1000, 1000), CropQuad.FULL, transform)

    /** Length of the part of the photo that the page shows between two positions, given as fractions of the page. */
    private fun PageGeometry.shownLength(fromX: Double, fromY: Double, toX: Double, toY: Double): Double {
        val (x1, y1) = toPhoto(fromX * size.width, fromY * size.height)
        val (x2, y2) = toPhoto(toX * size.width, toY * size.height)
        return hypot(x2 - x1, y2 - y1)
    }

    @Test
    fun `stored values are read back on turned and mirrored pages`() {
        turnsAndFlips().forEach { transform ->
            listOf(Straightening(), Straightening(-3.5f, 12, -30), Straightening(15f, 1, 29)).forEach {
                assertThat(Straightening.of(it.applyTo(transform)), "$it on $transform").isEqualTo(it)
            }
        }
    }

    @Test
    fun `positive vertical tilt widens the top the user sees`() {
        turnsAndFlips().forEach { transform ->
            val page = geometry(Straightening(verticalTilt = 20).applyTo(transform))
            assertThat(page.shownLength(0.0, 1.0, 1.0, 1.0), "$transform")
                .isGreaterThan(page.shownLength(0.0, 0.0, 1.0, 0.0) * 1.1)
        }
    }

    @Test
    fun `positive horizontal tilt heightens the left side the user sees`() {
        turnsAndFlips().forEach { transform ->
            val page = geometry(Straightening(horizontalTilt = 20).applyTo(transform))
            assertThat(page.shownLength(1.0, 0.0, 1.0, 1.0), "$transform")
                .isGreaterThan(page.shownLength(0.0, 0.0, 0.0, 1.0) * 1.1)
        }
    }

    @Test
    fun `positive angle turns the shown page clockwise`() {
        turnsAndFlips().forEach { transform ->
            fun direction(of: PageGeometry): Pair<Double, Double> {
                val (x1, y1) = of.toPage(0.5, 0.5)
                val (x2, y2) = of.toPage(0.6, 0.5)
                return x2 - x1 to y2 - y1
            }
            val (x, y) = direction(geometry(transform))
            val (turnedX, turnedY) = direction(geometry(Straightening(degrees = 10f).applyTo(transform)))
            assertThat(x * turnedY - y * turnedX, "$transform").isGreaterThan(0.0)
        }
    }

    @Test
    fun `reset keeps the other edits`() {
        val stored = PageTransform(filter = PageFilter.SHARPEN, flipVertical = true)
        assertThat(Straightening().applyTo(Straightening(4f, 3, 2).applyTo(stored))).isEqualTo(stored)
    }

    @Test
    fun `strongest correction never shows anything outside the photo`() {
        val page = geometry(Straightening(15f, 30, -30).applyTo(PageTransform()))
        listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0).forEach { (across, down) ->
            val (x, y) = page.toPhoto(across * page.size.width, down * page.size.height)
            assertThat(x in -0.002..1.002 && y in -0.002..1.002, "$x, $y").isTrue()
        }
    }

    @Test
    fun `angles are written with one decimal`() {
        listOf(0f to "0.0°", -0.04f to "0.0°", -3.5f to "−3.5°", -0.5f to "−0.5°", 15f to "15.0°").forEach { (angle, text) ->
            assertThat(angle.toDegreesText()).isEqualTo(text)
        }
    }
}
