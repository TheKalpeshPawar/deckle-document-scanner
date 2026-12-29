package com.thekalpeshpawar.documentscanner.core.model.geometry

/** A point in image space as fractions of the image width and height; valid points lie in 0..1. */
data class NormalizedPoint(val x: Float, val y: Float) {
    /** True when both coordinates are finite and within 0..1. */
    val isInBounds: Boolean get() = x in 0f..1f && y in 0f..1f
}

/** A size in whole pixels. */
data class PixelSize(val width: Int, val height: Int)

/** The four corners of a crop quad. */
enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT }
