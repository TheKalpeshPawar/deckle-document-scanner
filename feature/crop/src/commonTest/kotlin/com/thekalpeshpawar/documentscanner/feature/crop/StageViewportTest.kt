package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThan
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageGeometry
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.test.Test

class StageViewportTest {
    private val area = Size(800f, 600f)
    private val photo = PixelSize(3000, 4000)

    private fun viewport(
        transform: PageTransform = PageTransform(),
        zoom: StageZoom = StageZoom(),
        quad: CropQuad = CropQuad.FULL,
        area: Size = this.area,
    ) = StageViewport(PageGeometry.of(photo, quad, transform), area, 20f, zoom)

    private fun assertNear(actual: Offset, expected: Offset, name: String) =
        assertThat((actual - expected).getDistance(), "$name: $actual, expected $expected").isLessThan(0.05f)

    @Test
    fun `touched points return to the same place on turned enlarged and moved photos`() {
        turnsAndFlips().forEach { transform ->
            val viewport = viewport(transform, StageZoom(3f, Offset(50f, -80f)))
            val position = Offset(123f, 456f)
            val point = viewport.toPhoto(position)
            val back = Offset(point.x, point.y)
            val shown = viewport.geometry.toPage(back.x.toDouble(), back.y.toDouble())
            assertNear(viewport.origin + Offset(shown.first.toFloat(), shown.second.toFloat()) * viewport.scale, position, "$transform")
        }
    }

    @Test
    fun `whole photo is centred with its free space`() {
        val viewport = viewport()
        assertNear(viewport.toView(NormalizedPoint(0f, 0f)), Offset(190f, 20f), "top left")
        assertNear(viewport.toView(NormalizedPoint(1f, 1f)), Offset(610f, 580f), "bottom right")
    }

    @Test
    fun `dragging right on a turned page moves up in the photo`() {
        val viewport = viewport(PageTransform(rotation = Rotation.CLOCKWISE_90))
        val moved = viewport.photoDistance(Offset(400f, 300f), Offset(30f, 0f))
        assertThat(moved.x).isBetween(-1e-4f, 1e-4f)
        assertThat(moved.y).isLessThan(-0.01f)
    }

    @Test
    fun `image is drawn where points are calculated`() {
        val tilted = Straightening(5f, 20, -10).applyTo(PageTransform(rotation = Rotation.CLOCKWISE_270))
        val viewport = viewport(tilted, quad = storedQuad)
        val matrix = viewport.drawingMatrix(300, 400)
        listOf(0.2f to 0.2f, 0.8f to 0.3f, 0.5f to 0.7f).forEach { (x, y) ->
            assertNear(matrix.map(Offset(x * 300, y * 400)), viewport.toView(NormalizedPoint(x, y)), "$x, $y")
        }
    }

    @Test
    fun `enlarging keeps the point under the fingers`() {
        val focus = Offset(420f, 310f)
        val before = viewport()
        val after = viewport(zoom = before.zoomed(4f, focus))
        val point = before.toPhoto(focus)
        assertThat((after.toPhoto(focus) - point).getDistance()).isLessThan(1e-3f)
    }

    @Test
    fun `zoom stays within its limits`() {
        assertThat(viewport().zoomed(100f, Offset.Zero).scale).isEqualTo(MAX_ZOOM)
        assertThat(viewport(zoom = StageZoom(2f, Offset(40f, 10f))).zoomed(0.01f, Offset(5f, 5f))).isEqualTo(StageZoom())
    }

    @Test
    fun `enlarged photo cannot be moved out of sight`() {
        val zoom = viewport(zoom = StageZoom(2f)).zoomed(1f, Offset.Zero, Offset(9999f, 9999f))
        val origin = viewport(zoom = zoom).origin
        assertNear(origin, Offset(20f, 20f), "origin")
    }

    @Test
    fun `area smaller than the free space still has a scale`() {
        assertThat(viewport(area = Size(10f, 10f)).scale.isFinite()).isEqualTo(true)
    }

    @Test
    fun `corner wins over an edge that is slightly closer`() {
        val small = quadOf(0.45f, 0.45f, 0.55f, 0.45f, 0.55f, 0.55f, 0.45f, 0.55f)
        val state = CropState(photoSize = photo, edits = CropEdits(small))
        val viewport = viewport()
        val corner = viewport.toView(small.topLeft)
        assertThat(viewport.handleAt(corner + Offset(11f, 0f), state, 48f, 12f)).isEqualTo(CropHandleId.TOP_LEFT)
        assertThat(viewport.handleAt(corner + Offset(21f, 0f), state, 48f, 12f)).isEqualTo(CropHandleId.TOP)
        assertThat(viewport.handleAt(corner - Offset(49f, 0f), state, 48f, 12f)).isNull()
    }
}
