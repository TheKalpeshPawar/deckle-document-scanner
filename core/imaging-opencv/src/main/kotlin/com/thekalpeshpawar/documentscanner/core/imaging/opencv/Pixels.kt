package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Applies the morphological [operation] with a square of [size] pixels. */
internal fun morph(source: Mat, target: Mat, operation: Int, size: Double) {
    val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(size, size))
    Imgproc.morphologyEx(source, target, operation, kernel)
    kernel.release()
}
