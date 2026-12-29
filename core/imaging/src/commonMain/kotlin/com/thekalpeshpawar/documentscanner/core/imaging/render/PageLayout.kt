package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotationCrop
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.model.transform.TransformStep
import kotlin.math.abs
import kotlin.math.roundToInt

/** Largest difference in pixels between two transforms that count as equal. */
private const val SAME_POSITION = 1e-3

/** Where the pixels of an image go on the finished page. */
internal class PageLayout(
    /** Size of the page in full resolution. */
    val size: PixelSize,
    /** Maps fractions of the image size to pixels of the page. */
    val toPage: Homography,
) {
    /** Size of the page with its longer edge at most [maxEdge] pixels. */
    fun sizeWithin(maxEdge: Int): PixelSize {
        val scale = scaleWithin(maxEdge)
        return PixelSize(
            (size.width * scale).roundToInt().coerceAtLeast(1),
            (size.height * scale).roundToInt().coerceAtLeast(1),
        )
    }

    /** Factor that shrinks the page to [maxEdge]; it is 1 when the page already fits. */
    fun scaleWithin(maxEdge: Int): Double = minOf(1.0, maxEdge.toDouble() / maxOf(size.width, size.height))

    /** This layout followed by [change], which gives a page of [newSize]. */
    fun then(newSize: PixelSize, change: Homography): PageLayout = PageLayout(newSize, change * toPage)

    /** Maps pixel centres of the image, decoded at [source] size, to pixel centres of the page drawn at [target] size. */
    fun pixelTransform(source: PixelSize, target: PixelSize): Homography =
        Homography.translation(-0.5, -0.5) *
            Homography.scaling(target.width.toDouble() / size.width, target.height.toDouble() / size.height) *
            toPage *
            Homography.scaling(1.0 / source.width, 1.0 / source.height) *
            Homography.translation(0.5, 0.5)
}

/** The layout of an image of [image] size, cropped to [quad] and changed by the geometric steps of [transform]. */
internal fun pageLayout(image: PixelSize, quad: CropQuad, transform: PageTransform): PageLayout {
    val cropped = quad.outputSize(image.width, image.height)
    val start = PageLayout(cropped, cropped.scaling() * Homography.fromUnitSquare(quad).inverse())
    return transform.steps().fold(start) { layout, step -> layout.after(step) }
}

/** True when this transform leaves every pixel of an image of [size] in its place. */
internal fun Homography.keepsPixels(size: PixelSize): Boolean {
    val right = size.width - 1.0
    val bottom = size.height - 1.0
    return listOf(0.0 to 0.0, right to 0.0, right to bottom, 0.0 to bottom).all { (x, y) ->
        val (newX, newY) = map(x, y)
        abs(newX - x) < SAME_POSITION && abs(newY - y) < SAME_POSITION
    }
}

private fun PixelSize.scaling(): Homography = Homography.scaling(width.toDouble(), height.toDouble())

private fun PageLayout.after(step: TransformStep): PageLayout = when (step) {
    is TransformStep.ApplyKeystone -> {
        val rect = largestRectIn(step.keystone.target)
        val tilt = size.scaling() * Homography.fromUnitSquare(step.keystone.target) * size.scaling().inverse()
        val cropped = PixelSize(
            ((rect.right - rect.left) * size.width).toInt().coerceAtLeast(1),
            ((rect.bottom - rect.top) * size.height).toInt().coerceAtLeast(1),
        )
        val centerX = (rect.left + rect.right) / 2 * size.width
        val centerY = (rect.top + rect.bottom) / 2 * size.height
        then(cropped, Homography.translation(cropped.width / 2.0 - centerX, cropped.height / 2.0 - centerY) * tilt)
    }
    is TransformStep.ApplyFineRotation -> {
        val cropped = FineRotationCrop.croppedSize(size.width, size.height, step.rotation)
        then(
            cropped,
            Homography.translation(cropped.width / 2.0, cropped.height / 2.0) *
                Homography.rotation(step.rotation.degrees.toDouble()) *
                Homography.translation(-size.width / 2.0, -size.height / 2.0),
        )
    }
    is TransformStep.ApplyRotation -> rotated(step.rotation)
    is TransformStep.ApplyFlip -> then(
        size,
        Homography.affine(
            if (step.horizontal) -1.0 else 1.0, 0.0, if (step.horizontal) size.width.toDouble() else 0.0,
            0.0, if (step.vertical) -1.0 else 1.0, if (step.vertical) size.height.toDouble() else 0.0,
        ),
    )
    is TransformStep.ApplyFilter -> this
}

private fun PageLayout.rotated(rotation: Rotation): PageLayout {
    val width = size.width.toDouble()
    val height = size.height.toDouble()
    val turn = when (rotation) {
        Rotation.NONE -> return this
        Rotation.CLOCKWISE_90 -> Homography.affine(0.0, -1.0, height, 1.0, 0.0, 0.0)
        Rotation.HALF_TURN -> Homography.affine(-1.0, 0.0, width, 0.0, -1.0, height)
        Rotation.CLOCKWISE_270 -> Homography.affine(0.0, 1.0, 0.0, -1.0, 0.0, width)
    }
    return then(if (rotation.swapsAspect) PixelSize(size.height, size.width) else size, turn)
}
