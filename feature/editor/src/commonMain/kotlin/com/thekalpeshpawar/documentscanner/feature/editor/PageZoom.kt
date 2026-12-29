package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** Largest enlargement of a page. */
internal const val MAX_ZOOM = 6f

/** How far the user enlarged and moved a page. */
internal data class PageZoom(
    /** 1 when the whole page is visible. */
    val scale: Float = 1f,
    /** Distance of the page from the centre in pixels. */
    val pan: Offset = Offset.Zero,
) {
    val isEnlarged: Boolean get() = scale > 1f

    /**
     * This zoom enlarged by [factor] around [focus] and moved by [distance]. [area] is the size of the viewer and
     * [page] the size of the whole page in it; the page always covers as much of the area as it can.
     */
    fun changed(factor: Float, focus: Offset, distance: Offset, area: Size, page: Size): PageZoom {
        val newScale = (scale * factor).coerceIn(1f, MAX_ZOOM)
        if (newScale == 1f) return PageZoom()
        val fromCenter = focus - Offset(area.width / 2, area.height / 2)
        val moved = fromCenter - (fromCenter - pan) * (newScale / scale) + distance
        val limitX = ((page.width * newScale - area.width) / 2).coerceAtLeast(0f)
        val limitY = ((page.height * newScale - area.height) / 2).coerceAtLeast(0f)
        return PageZoom(newScale, Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY)))
    }
}

/** Largest size with the shape of [width] by [height] that fits into this size. */
internal fun Size.fitting(width: Int, height: Int): Size {
    val scale = minOf(this.width / width, this.height / height)
    return Size(width * scale, height * scale)
}

/** Longest edge in pixels of the preview for a viewer whose longer edge has [pixels] pixels. */
internal fun previewEdge(pixels: Int): Int = if (pixels <= SMALL_PREVIEW) SMALL_PREVIEW else LARGE_PREVIEW

private const val SMALL_PREVIEW = 1024
private const val LARGE_PREVIEW = 2048
