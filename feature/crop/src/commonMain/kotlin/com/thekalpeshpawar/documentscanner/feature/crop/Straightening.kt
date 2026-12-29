package com.thekalpeshpawar.documentscanner.feature.crop

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.math.roundToInt

/** Part of the page size by which the strongest tilt moves two corners. */
private const val MAX_INSET = 0.2f

/** Small corrections of the finished page, in the directions in which the user sees it. */
data class Straightening(
    /** Rotation in degrees, positive is clockwise, for example `-3.5`. */
    val degrees: Float = 0f,
    /** From -[MAX_TILT] to [MAX_TILT]; positive makes the top wider and the bottom narrower. */
    val verticalTilt: Int = 0,
    /** From -[MAX_TILT] to [MAX_TILT]; positive makes the left side taller and the right side shorter. */
    val horizontalTilt: Int = 0,
) {
    /** [transform] with these corrections; its rotation, flips and filter stay the same. */
    fun applyTo(transform: PageTransform): PageTransform {
        val (vertical, horizontal) = transform.toContent(verticalTilt, horizontalTilt)
        return transform.copy(
            keystone = keystoneOf(vertical, horizontal),
            fineRotation = FineRotation.create(if (transform.isMirrored) -degrees else degrees).getOrNull() ?: FineRotation.NONE,
        )
    }

    companion object {
        /** Largest tilt in each direction. */
        const val MAX_TILT = 30

        /** The corrections in [transform]. */
        fun of(transform: PageTransform): Straightening {
            val target = transform.keystone.target
            val (vertical, horizontal) = transform.toSeen(
                vertical = tiltOf(target.bottomLeft.x - target.topLeft.x),
                horizontal = tiltOf(target.topRight.y - target.topLeft.y),
            )
            val degrees = transform.fineRotation.degrees
            return Straightening(if (transform.isMirrored && degrees != 0f) -degrees else degrees, vertical, horizontal)
        }
    }
}

/** True when the page is mirrored, so that rotations appear in the opposite direction. */
private val PageTransform.isMirrored: Boolean get() = flipHorizontal != flipVertical

/** The vertical and horizontal tilt of the page before its rotation and flips, for tilts as the user sees them. */
private fun PageTransform.toContent(vertical: Int, horizontal: Int): Pair<Int, Int> {
    val turnedVertical = if (flipVertical) -vertical else vertical
    val turnedHorizontal = if (flipHorizontal) -horizontal else horizontal
    return when (rotation) {
        Rotation.NONE -> turnedVertical to turnedHorizontal
        Rotation.CLOCKWISE_90 -> -turnedHorizontal to turnedVertical
        Rotation.HALF_TURN -> -turnedVertical to -turnedHorizontal
        Rotation.CLOCKWISE_270 -> turnedHorizontal to -turnedVertical
    }
}

/** The vertical and horizontal tilt as the user sees them, for tilts before the rotation and flips. */
private fun PageTransform.toSeen(vertical: Int, horizontal: Int): Pair<Int, Int> {
    val (turnedVertical, turnedHorizontal) = when (rotation) {
        Rotation.NONE -> vertical to horizontal
        Rotation.CLOCKWISE_90 -> horizontal to -vertical
        Rotation.HALF_TURN -> -vertical to -horizontal
        Rotation.CLOCKWISE_270 -> -horizontal to vertical
    }
    return (if (flipVertical) -turnedVertical else turnedVertical) to (if (flipHorizontal) -turnedHorizontal else turnedHorizontal)
}

private fun keystoneOf(vertical: Int, horizontal: Int): Keystone {
    val top = insetOf(-vertical)
    val bottom = insetOf(vertical)
    val left = insetOf(-horizontal)
    val right = insetOf(horizontal)
    val target = CropQuad.ordered(
        listOf(
            NormalizedPoint(top, left),
            NormalizedPoint(1 - top, right),
            NormalizedPoint(1 - bottom, 1 - right),
            NormalizedPoint(bottom, 1 - left),
        ),
    )
    return target.getOrNull()?.let { Keystone(it) } ?: Keystone.NONE
}

/** How far a side moves inwards, as a fraction of the page size, when [tilt] makes it smaller. */
private fun insetOf(tilt: Int): Float = tilt.coerceIn(0, Straightening.MAX_TILT) * MAX_INSET / Straightening.MAX_TILT

private fun tiltOf(inset: Float): Int =
    (inset * Straightening.MAX_TILT / MAX_INSET).roundToInt().coerceIn(-Straightening.MAX_TILT, Straightening.MAX_TILT)
