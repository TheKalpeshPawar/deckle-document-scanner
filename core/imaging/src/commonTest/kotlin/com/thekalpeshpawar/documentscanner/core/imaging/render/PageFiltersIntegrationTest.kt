package com.thekalpeshpawar.documentscanner.core.imaging.render

import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import assertk.assertions.isSameInstanceAs
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.colorAt
import com.thekalpeshpawar.documentscanner.core.imaging.gray
import com.thekalpeshpawar.documentscanner.core.imaging.imageOf
import com.thekalpeshpawar.documentscanner.core.imaging.loadOpenCv
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import kotlin.math.abs
import kotlin.test.Test

private const val WIDTH = 450
private const val HEIGHT = 600

class PageFiltersIntegrationTest {
    private val filters = OpenCvImageFilters()

    init {
        loadOpenCv()
    }

    private fun DecodedImage.red(x: Int, y: Int) = colorAt(x, y) shr 16 and 0xFF

    private fun DecodedImage.green(x: Int, y: Int) = colorAt(x, y) shr 8 and 0xFF

    private fun DecodedImage.blue(x: Int, y: Int) = colorAt(x, y) and 0xFF

    private fun color(red: Double, green: Double, blue: Double) = (red.toInt() shl 16) or (green.toInt() shl 8) or blue.toInt()

    /** Light from 1 at the left to 0.6 at the right. */
    private fun light(x: Int, width: Int = WIDTH) = 1 - 0.4 * x / width

    /** True on dark strokes that repeat over the page, below a free top. */
    private fun isInk(x: Int, y: Int, unit: Int = 1) = y / unit > 100 && y / unit % 40 < 3 && x / unit % 50 < 40

    /** Yellowish paper in uneven light with strokes of [ink]. */
    private fun page(unit: Int = 1, ink: Triple<Double, Double, Double> = Triple(60.0, 60.0, 60.0)) =
        imageOf(WIDTH * unit, HEIGHT * unit) { x, y ->
            val light = light(x, WIDTH * unit)
            val (red, green, blue) = if (isInk(x, y, unit)) ink else Triple(240.0, 230.0, 200.0)
            color(red * light, green * light, blue * light)
        }

    /** Positions on empty paper across the light, away from strokes and edges. */
    private val paper = listOf(10, 110, 210, 310, 410).flatMap { x -> listOf(30, 257, 500).map { x to it / 40 * 40 + 20 } }

    /** Positions in the middle of strokes. */
    private val ink = listOf(20, 120, 220, 320, 420).flatMap { x -> listOf(121, 321, 561).map { x to it } }

    @Test
    fun originalIsTheSameImageAndOtherFiltersMakeACopy() {
        val image = page()
        val before = paper.map { (x, y) -> image.colorAt(x, y) }
        assertThat(filters.apply(image, PageFilter.ORIGINAL)).isSameInstanceAs(image)
        PageFilter.entries.forEach { filters.apply(image, it) }
        assertThat(paper.map { (x, y) -> image.colorAt(x, y) }).isEqualTo(before)
    }

    @Test
    fun grayscaleWeighsTheColours() {
        listOf(0xFF0000 to 76, 0x00FF00 to 150, 0x0000FF to 29, 0xFFFFFF to 255).forEach { (color, gray) ->
            val drawn = filters.apply(imageOf(3, 3) { _, _ -> color }, PageFilter.GRAYSCALE)
            assertThat(drawn.colorAt(1, 1), "gray of $color").isEqualTo(gray * 0x010101)
        }
    }

    @Test
    fun blackAndWhiteFindsInkInLightAndShadow() {
        val drawn = filters.apply(page(ink = Triple(150.0, 150.0, 140.0)), PageFilter.BLACK_AND_WHITE)
        paper.forEach { (x, y) -> assertThat(drawn.colorAt(x, y), "paper at $x, $y").isEqualTo(0xFFFFFF) }
        ink.forEach { (x, y) -> assertThat(drawn.green(x, y), "ink at $x, $y").isLessThan(16) }
        for (y in 0 until HEIGHT step 7) for (x in 0 until WIDTH step 5) assertThat(drawn.red(x, y)).isEqualTo(drawn.blue(x, y))
    }

    @Test
    fun blackAndWhiteKeepsFaintLinesBesideDarkInk() {
        val image = imageOf(WIDTH, HEIGHT) { x, y -> gray(if (x in 200..230) 30 else if (y % 40 in 10..12) 170 else 230) }
        val drawn = filters.apply(image, PageFilter.BLACK_AND_WHITE)
        for (x in 5 until WIDTH - 5) if (x !in 195..235) {
            assertThat(drawn.green(x, 291), "faint line at $x").isBetween(1, 200)
            assertThat(drawn.green(x, 310), "paper at $x").isEqualTo(255)
        }
    }

    @Test
    fun autoEnhanceMakesPaperWhiteEverywhere() {
        val drawn = filters.apply(page(), PageFilter.AUTO_ENHANCE)
        paper.forEach { (x, y) -> assertThat(drawn.colorAt(x, y), "paper at $x, $y").isEqualTo(0xFFFFFF) }
        ink.forEach { (x, y) -> assertThat(drawn.green(x, y), "ink at $x, $y").isLessThan(60) }
    }

    @Test
    fun autoEnhanceKeepsTheColourOfInk() {
        val drawn = filters.apply(page(ink = Triple(200.0, 40.0, 40.0)), PageFilter.AUTO_ENHANCE)
        ink.forEach { (x, y) -> assertThat(drawn.red(x, y) - drawn.blue(x, y), "ink at $x, $y").isGreaterThan(100) }
    }

    @Test
    fun largeDarkAreasStayDarkAndEven() {
        val image = imageOf(WIDTH, HEIGHT) { x, y ->
            val isPicture = x in 200..400 && y in 300..500
            if (y < 50 || isPicture) color(30.0, 50.0, 150.0) else color(240.0, 240.0, 240.0)
        }
        val places = listOf(20 to 5, 225 to 20, 430 to 40, 300 to 400, 215 to 315)
        val enhanced = filters.apply(image, PageFilter.AUTO_ENHANCE)
        places.forEach { (x, y) ->
            assertThat(enhanced.red(x, y), "red at $x, $y").isLessThan(60)
            assertThat(abs(enhanced.blue(x, y) - enhanced.blue(300, 400)), "blue step at $x, $y").isLessThan(30)
        }
        val inked = filters.apply(image, PageFilter.BLACK_AND_WHITE)
        places.forEach { (x, y) -> assertThat(inked.colorAt(x, y), "ink at $x, $y").isEqualTo(0) }
    }

    @Test
    fun emptyPageStaysEmpty() {
        val image = imageOf(WIDTH, HEIGHT) { x, y -> (205 + (x * 7 + y * 13) % 11) * 0x010101 }
        listOf(PageFilter.BLACK_AND_WHITE, PageFilter.AUTO_ENHANCE).forEach { filter ->
            val drawn = filters.apply(image, filter)
            for (y in 0 until HEIGHT step 11) for (x in 0 until WIDTH step 7) {
                assertThat(drawn.green(x, y), "$filter at $x, $y").isGreaterThan(240)
            }
        }
    }

    @Test
    fun sharpenStrengthensEdgesWithoutChangingColours() {
        val image = imageOf(WIDTH, HEIGHT) { x, _ -> if (x < 200) 0x80604A else 0xB0907A }
        val drawn = filters.apply(image, PageFilter.SHARPEN)
        listOf(50, 256, 512, 599).forEach { y ->
            assertThat(drawn.colorAt(100, y)).isEqualTo(0x80604A)
            assertThat(drawn.colorAt(300, y)).isEqualTo(0xB0907A)
            assertThat(drawn.green(199, y), "dark side").isLessThan(0x60)
            assertThat(drawn.green(200, y), "light side").isGreaterThan(0x90)
            assertThat(drawn.red(199, y) - drawn.blue(199, y), "colour of the edge").isBetween(0x80 - 0x4A - 2, 0x80 - 0x4A + 2)
        }
    }

    @Test
    fun smallCopyLooksLikeTheFullPage() {
        listOf(PageFilter.BLACK_AND_WHITE, PageFilter.AUTO_ENHANCE).forEach { filter ->
            val small = filters.apply(page(), filter)
            val full = filters.apply(page(unit = 4), filter)
            (paper + ink).forEach { (x, y) ->
                assertThat(abs(small.green(x, y) - full.green(x * 4 + 2, y * 4 + 2)), "$filter at $x, $y").isLessThan(25)
            }
        }
    }

    @Test
    fun tinyAndExtremeImagesAreFiltered() {
        val sizes = listOf(1 to 1, 1 to 700, 900 to 1, 2 to 3)
        listOf(0x000000, 0xFFFFFF, 0x123456).forEach { color ->
            sizes.forEach { (width, height) ->
                PageFilter.entries.forEach { filter ->
                    val drawn = filters.apply(imageOf(width, height) { _, _ -> color }, filter)
                    assertThat(drawn.width to drawn.height, "$filter").isEqualTo(width to height)
                    if (color == 0x000000 || color == 0xFFFFFF) assertThat(drawn.colorAt(0, 0), "$filter of $color").isEqualTo(color)
                }
            }
        }
    }
}
