package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Applies a perspective transform to an image. */
object ImageWarper {
    /**
     * Draws [source] into [target], a new image of [width] by [height] pixels.
     * [matrix] holds the nine values, row by row, that map pixel centres of the source to the target.
     */
    fun warp(source: Mat, target: Mat, matrix: DoubleArray, width: Int, height: Int) {
        val transform = Mat(3, 3, CvType.CV_64F)
        try {
            transform.put(0, 0, *matrix)
            Imgproc.warpPerspective(
                source,
                target,
                transform,
                Size(width.toDouble(), height.toDouble()),
                Imgproc.INTER_LANCZOS4,
                Core.BORDER_REPLICATE,
            )
        } finally {
            transform.release()
        }
    }
}
