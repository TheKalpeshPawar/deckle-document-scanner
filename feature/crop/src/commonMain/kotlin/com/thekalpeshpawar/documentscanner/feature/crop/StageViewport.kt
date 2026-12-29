package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageGeometry
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint

/** Largest enlargement of the photo. */
internal const val MAX_ZOOM = 6f

/** How far the user enlarged and moved the photo. */
internal data class StageZoom(
    /** 1 when the whole photo is visible. */
    val scale: Float = 1f,
    /** Distance of the photo from the centre in pixels. */
    val pan: Offset = Offset.Zero,
)

/** Maps points between the photo and the screen; every point is drawn and touched through it. */
internal class StageViewport(
    val geometry: PageGeometry,
    /** Size in pixels of the area that shows the photo. */
    private val area: Size,
    /** Free space in pixels around the whole photo. */
    private val margin: Float,
    val zoom: StageZoom = StageZoom(),
) {
    private val fit = minOf(
        (area.width - 2 * margin).coerceAtLeast(1f) / geometry.size.width,
        (area.height - 2 * margin).coerceAtLeast(1f) / geometry.size.height,
    )

    /** Screen pixels per pixel of the full-size page. */
    val scale: Float = fit * zoom.scale

    /** Size of the shown page on the screen. */
    val pageSize = Size(geometry.size.width * scale, geometry.size.height * scale)

    /** Position of the top left corner of the shown page. */
    val origin = Offset((area.width - pageSize.width) / 2 + zoom.pan.x, (area.height - pageSize.height) / 2 + zoom.pan.y)

    /** The screen position of [point] of the photo. */
    fun toView(point: NormalizedPoint): Offset {
        val (x, y) = geometry.toPage(point.x.toDouble(), point.y.toDouble())
        return Offset(origin.x + x.toFloat() * scale, origin.y + y.toFloat() * scale)
    }

    /** The point of the photo at [position] on the screen, as fractions of the photo size; it can lie outside the photo. */
    fun toPhoto(position: Offset): Offset {
        val (x, y) = geometry.toPhoto(((position.x - origin.x) / scale).toDouble(), ((position.y - origin.y) / scale).toDouble())
        return Offset(x.toFloat(), y.toFloat())
    }

    /** The change of a point of the photo that starts at [from] on the screen and moves by [distance]. */
    fun photoDistance(from: Offset, distance: Offset): Offset = toPhoto(from + distance) - toPhoto(from)

    /** The zoom after enlarging by [factor] around [focus] and moving by [distance]. */
    fun zoomed(factor: Float, focus: Offset, distance: Offset = Offset.Zero): StageZoom {
        val newScale = (zoom.scale * factor).coerceIn(1f, MAX_ZOOM)
        val fromCenter = focus - Offset(area.width / 2, area.height / 2)
        val pan = fromCenter - (fromCenter - zoom.pan) * (newScale / zoom.scale) + distance
        val limitX = ((geometry.size.width * fit * newScale - area.width) / 2 + margin).coerceAtLeast(0f)
        val limitY = ((geometry.size.height * fit * newScale - area.height) / 2 + margin).coerceAtLeast(0f)
        return if (newScale == 1f) StageZoom() else StageZoom(newScale, Offset(pan.x.coerceIn(-limitX, limitX), pan.y.coerceIn(-limitY, limitY)))
    }

    /** The transform that draws a copy of the photo with [width] by [height] pixels at its place on the screen. */
    fun drawingMatrix(width: Int, height: Int): Matrix {
        val m = geometry.matrix
        fun row(index: Int, offset: Float) = List(3) { (m[index * 3 + it] * scale + m[6 + it] * offset).toFloat() }
        val (a, b, c) = row(0, origin.x)
        val (d, e, f) = row(1, origin.y)
        return Matrix(
            floatArrayOf(
                a / width, d / width, 0f, (m[6] / width).toFloat(),
                b / height, e / height, 0f, (m[7] / height).toFloat(),
                0f, 0f, 1f, 0f,
                c, f, 0f, m[8].toFloat(),
            ),
        )
    }
}
