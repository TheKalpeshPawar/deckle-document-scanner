package com.thekalpeshpawar.documentscanner.feature.crop

import assertk.assertThat
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import kotlin.test.Test

class QuadDragTest {
    @Test
    fun `corner stops at the edge of the photo`() {
        assertThat(storedQuad.moved(CropHandleId.TOP_LEFT, -5f, -5f)?.topLeft).isEqualTo(NormalizedPoint(0f, 0f))
        assertThat(storedQuad.moved(CropHandleId.BOTTOM_RIGHT, 5f, 5f)?.bottomRight).isEqualTo(NormalizedPoint(1f, 1f))
    }

    @Test
    fun `each corner moves only itself`() {
        CropHandleId.entries.filter { it.isCorner }.forEach { handle ->
            val moved = storedQuad.moved(handle, 0.05f, -0.03f)!!
            val changed = storedQuad.corners.indices.filter { storedQuad.corners[it] != moved.corners[it] }
            assertThat(changed, handle.name).isEqualTo(listOf(handle.corners.single().ordinal))
        }
    }

    @Test
    fun `edge keeps its shape when one of its ends reaches the photo edge`() {
        val slanted = quadOf(0.1f, 0.3f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)
        val moved = slanted.moved(CropHandleId.TOP, 0f, -0.5f)!!
        assertThat(moved.topRight.y).isCloseTo(0f, 1e-5f)
        assertThat(moved.topLeft.y).isCloseTo(0.2f, 1e-5f)
        assertThat(moved.bottomLeft).isEqualTo(slanted.bottomLeft)
    }

    @Test
    fun `moves that break the page are refused`() {
        listOf(
            Triple(CropHandleId.TOP_LEFT, 0.5f, 0.5f),
            Triple(CropHandleId.TOP_LEFT, 0.7f, 0f),
            Triple(CropHandleId.TOP, 0f, 0.7f),
            Triple(CropHandleId.LEFT, 0.599f, 0f),
        ).forEach { (handle, dx, dy) -> assertThat(storedQuad.moved(handle, dx, dy), "$handle $dx $dy").isNull() }
    }

    @Test
    fun `whole photo can be made smaller from every handle`() {
        CropHandleId.entries.forEach { handle ->
            val start = CropQuad.FULL.position(handle)
            val moved = CropQuad.FULL.moved(handle, (0.5f - start.x) / 2, (0.5f - start.y) / 2)
            assertThat(moved, handle.name).isNotNull()
        }
    }
}
