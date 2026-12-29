package com.thekalpeshpawar.documentscanner.core.model.transform

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import kotlin.jvm.JvmInline

/** Quarter-turn rotation of a page, clockwise. */
enum class Rotation(val degrees: Int) {
    NONE(0),
    CLOCKWISE_90(90),
    HALF_TURN(180),
    CLOCKWISE_270(270),
    ;

    /** True when the page's width and height swap on screen. */
    val swapsAspect: Boolean get() = degrees % 180 != 0

    /** This rotation turned a further 90 degrees clockwise. */
    fun turnedClockwise(): Rotation = fromDegrees(degrees + 90)

    /** This rotation turned 90 degrees counter-clockwise. */
    fun turnedCounterClockwise(): Rotation = fromDegrees(degrees - 90)

    companion object {
        /** The rotation for any multiple of 90 degrees, negative values included. */
        fun fromDegrees(degrees: Int): Rotation {
            require(degrees % 90 == 0) { "rotation must be a multiple of 90 degrees" }
            val normalized = ((degrees % 360) + 360) % 360
            return entries.first { it.degrees == normalized }
        }
    }
}

/** Reasons a fine rotation angle is rejected. */
enum class FineRotationError : Error {
    /** The angle is outside [FineRotation.MIN_DEGREES]..[FineRotation.MAX_DEGREES]. */
    OUT_OF_RANGE,

    /** The angle is not a finite number. */
    NOT_FINITE,
}

/** Small straightening rotation of a page in degrees, positive is clockwise. */
@JvmInline
value class FineRotation private constructor(val degrees: Float) {
    /** True when the angle has no effect. */
    val isNone: Boolean get() = degrees == 0f

    companion object {
        /** Smallest allowed angle, in degrees. */
        const val MIN_DEGREES = -15f

        /** Largest allowed angle, in degrees. */
        const val MAX_DEGREES = 15f

        /** No fine rotation. */
        val NONE: FineRotation = FineRotation(0f)

        /** Validates [degrees] as a fine rotation angle. */
        fun create(degrees: Float): Result<FineRotation, FineRotationError> = when {
            !degrees.isFinite() -> Result.Error(FineRotationError.NOT_FINITE)
            degrees !in MIN_DEGREES..MAX_DEGREES -> Result.Error(FineRotationError.OUT_OF_RANGE)
            else -> Result.Success(FineRotation(if (degrees == -0f) 0f else degrees))
        }
    }
}

/**
 * Keystone correction of the warped page, held as the target positions of its four corners:
 * the warped page's corners are moved to [target] by a second perspective transform.
 */
data class Keystone(val target: CropQuad) {
    /** True when the corners stay where they are. */
    val isNone: Boolean get() = target == CropQuad.FULL

    companion object {
        /** No keystone correction. */
        val NONE: Keystone = Keystone(CropQuad.FULL)
    }
}

/** The five page filters. */
enum class PageFilter { ORIGINAL, GRAYSCALE, BLACK_AND_WHITE, AUTO_ENHANCE, SHARPEN }

/** One rendering step, applied to the warped page in the order of [PageTransform.steps]. */
sealed interface TransformStep {
    /** Moves the page corners to the keystone target. */
    data class ApplyKeystone(val keystone: Keystone) : TransformStep

    /** Rotates by a small angle and crops to the largest upright rectangle. */
    data class ApplyFineRotation(val rotation: FineRotation) : TransformStep

    /** Rotates by a quarter-turn multiple. */
    data class ApplyRotation(val rotation: Rotation) : TransformStep

    /** Mirrors the page. */
    data class ApplyFlip(val horizontal: Boolean, val vertical: Boolean) : TransformStep

    /** Applies a filter. */
    data class ApplyFilter(val filter: PageFilter) : TransformStep
}

/** Every edit applied to a page at render time; only the perspective warp is stored as pixels. */
data class PageTransform(
    val keystone: Keystone = Keystone.NONE,
    val fineRotation: FineRotation = FineRotation.NONE,
    val rotation: Rotation = Rotation.NONE,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val filter: PageFilter = PageFilter.ORIGINAL,
) {
    /**
     * The steps that change the image, in the fixed render order:
     * keystone, fine rotation, quarter-turn rotation, flip, filter.
     */
    fun steps(): List<TransformStep> = buildList {
        if (!keystone.isNone) add(TransformStep.ApplyKeystone(keystone))
        if (!fineRotation.isNone) add(TransformStep.ApplyFineRotation(fineRotation))
        if (rotation != Rotation.NONE) add(TransformStep.ApplyRotation(rotation))
        if (flipHorizontal || flipVertical) add(TransformStep.ApplyFlip(flipHorizontal, flipVertical))
        if (filter != PageFilter.ORIGINAL) add(TransformStep.ApplyFilter(filter))
    }
}
