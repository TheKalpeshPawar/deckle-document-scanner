package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.opencv.ImageWarper
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.opencv.core.CvType
import org.opencv.core.Mat

internal actual fun warpImage(source: DecodedImage, matrix: DoubleArray, size: PixelSize): DecodedImage {
    val input = pixelBuffer(source.width, source.height)
    input.asIntBuffer().put(source.image.pixels)
    val output = pixelBuffer(size.width, size.height)
    val pixels = Mat(source.height, source.width, CvType.CV_8UC4, input)
    val warped = Mat(size.height, size.width, CvType.CV_8UC4, output)
    try {
        ImageWarper.warp(pixels, warped, matrix, size.width, size.height)
        val result = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB)
        output.asIntBuffer().get(result.pixels)
        return DecodedImage(result)
    } finally {
        pixels.release()
        warped.release()
    }
}

/** Memory outside the Java heap for an image with four bytes per pixel. */
internal fun pixelBuffer(width: Int, height: Int): ByteBuffer =
    ByteBuffer.allocateDirect(Math.multiplyExact(width * 4, height)).order(ByteOrder.nativeOrder())

/** The pixels of an image of type `TYPE_INT_RGB`, one number per pixel. */
internal val BufferedImage.pixels: IntArray get() = (raster.dataBuffer as DataBufferInt).data
