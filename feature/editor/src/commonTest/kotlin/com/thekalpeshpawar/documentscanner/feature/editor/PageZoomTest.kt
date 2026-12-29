package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class PageZoomTest {
    private val area = Size(400f, 800f)
    private val page = Size(400f, 500f)

    private fun PageZoom.changed(factor: Float, focus: Offset = Offset(200f, 400f), distance: Offset = Offset.Zero) =
        changed(factor, focus, distance, area, page)

    @Test
    fun `point under the fingers stays in place`() {
        val focus = Offset(300f, 450f)
        val before = PageZoom(4f, Offset(20f, -30f))
        val after = before.changed(1.2f, focus)
        fun onPage(zoom: PageZoom) = (focus - Offset(200f, 400f) - zoom.pan) / zoom.scale
        assertThat((onPage(after) - onPage(before)).getDistance() < 0.01f).isEqualTo(true)
    }

    @Test
    fun `page cannot be moved out of the viewer`() {
        assertThat(PageZoom(2f).changed(1f, distance = Offset(9999f, -9999f)).pan).isEqualTo(Offset(200f, -100f))
        assertThat(PageZoom(1.2f).changed(1f, distance = Offset(0f, 50f)).pan.y).isEqualTo(0f)
    }

    @Test
    fun `scale stays in its limits and the whole page is centred`() {
        assertThat(PageZoom(5f).changed(100f).scale).isEqualTo(MAX_ZOOM)
        assertThat(PageZoom(2f, Offset(50f, 50f)).changed(0.1f)).isEqualTo(PageZoom())
    }

    @Test
    fun `page fits into the viewer in both shapes`() {
        assertThat(area.fitting(100, 100)).isEqualTo(Size(400f, 400f))
        assertThat(area.fitting(10, 100)).isEqualTo(Size(80f, 800f))
    }
}
