package com.thekalpeshpawar.documentscanner.core.model.transform

import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Size of the page after a fine rotation, cropped so no blank corners remain. */
object FineRotationCrop {

    /** The largest upright rectangle that fits inside a [width] by [height] page rotated by [rotation]. */
    fun croppedSize(width: Int, height: Int, rotation: FineRotation): PixelSize {
        require(width > 0 && height > 0) { "page size must be positive" }
        if (rotation.isNone) return PixelSize(width, height)
        val radians = rotation.degrees.toDouble() * PI / 180.0
        val sinA = abs(sin(radians))
        val cosA = abs(cos(radians))
        val longSide = max(width, height).toDouble()
        val shortSide = min(width, height).toDouble()
        val (cropWidth, cropHeight) = if (shortSide <= 2.0 * sinA * cosA * longSide || abs(sinA - cosA) < 1e-10) {
            val half = 0.5 * shortSide
            if (width >= height) half / sinA to half / cosA else half / cosA to half / sinA
        } else {
            val cos2A = cosA * cosA - sinA * sinA
            (width * cosA - height * sinA) / cos2A to (height * cosA - width * sinA) / cos2A
        }
        return PixelSize(
            floor(cropWidth).toInt().coerceIn(1, width),
            floor(cropHeight).toInt().coerceIn(1, height),
        )
    }
}
