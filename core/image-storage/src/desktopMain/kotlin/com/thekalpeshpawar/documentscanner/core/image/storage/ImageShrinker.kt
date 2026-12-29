package com.thekalpeshpawar.documentscanner.core.image.storage

import java.awt.Color
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt

/** Number of colour values per pixel. */
private const val CHANNELS = 3

/**
 * A copy of this image with [newWidth] by [newHeight] pixels, drawn on white.
 * Each new pixel is the average of the area it covers. The new size must not exceed the size of this image.
 */
internal fun BufferedImage.shrunkTo(newWidth: Int, newHeight: Int): BufferedImage {
    val columns = PixelShares(width, newWidth)
    val rows = PixelShares(height, newHeight)
    val weight = (newWidth.toDouble() / width * newHeight / height).toFloat()
    val result = BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB)
    val resultPixels = result.pixels()
    val line = BufferedImage(width, 1, BufferedImage.TYPE_INT_RGB)
    val linePixels = line.pixels()
    val lineSums = FloatArray(newWidth * CHANNELS)
    var current = FloatArray(newWidth * CHANNELS)
    var next = FloatArray(newWidth * CHANNELS)
    val graphics = line.createGraphics().apply { color = Color.WHITE }
    for (y in 0 until height) {
        graphics.fillRect(0, 0, width, 1)
        graphics.drawImage(this, 0, -y, null)
        columns.sum(linePixels, lineSums)
        val share = rows.share[y]
        for (index in lineSums.indices) {
            current[index] += lineSums[index] * share
            next[index] += lineSums[index] * (1 - share)
        }
        val row = rows.target[y]
        if (y == height - 1 || rows.target[y + 1] != row) {
            for (x in 0 until newWidth) resultPixels[row * newWidth + x] = current.colorAt(x, weight)
            current = next.also { next = current }
            next.fill(0f)
        }
    }
    graphics.dispose()
    return result
}

/** How the pixels along one edge of [source] pixels spread over an edge of [size] pixels. */
private class PixelShares(source: Int, size: Int) {
    /** Index of the first new pixel that each source pixel covers. */
    val target = IntArray(source)

    /** Part of each source pixel in its first new pixel, from 0 to 1; the rest is in the following one. */
    val share = FloatArray(source)

    init {
        val scale = size.toDouble() / source
        for (index in 0 until source) {
            val start = index * scale
            val first = start.toInt().coerceAtMost(size - 1)
            target[index] = first
            share[index] = if (first == size - 1) 1f else ((first + 1 - start) / scale).coerceAtMost(1.0).toFloat()
        }
    }

    /** Adds up the colours of [pixels] for each new pixel in [sums]. */
    fun sum(pixels: IntArray, sums: FloatArray) {
        sums.fill(0f)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val red = (pixel shr 16 and 0xFF).toFloat()
            val green = (pixel shr 8 and 0xFF).toFloat()
            val blue = (pixel and 0xFF).toFloat()
            val part = share[index]
            val offset = target[index] * CHANNELS
            sums[offset] += red * part
            sums[offset + 1] += green * part
            sums[offset + 2] += blue * part
            if (part < 1f) {
                val rest = 1 - part
                sums[offset + 3] += red * rest
                sums[offset + 4] += green * rest
                sums[offset + 5] += blue * rest
            }
        }
    }
}

/** The colour of pixel [x] from its sums, multiplied by [weight]. */
private fun FloatArray.colorAt(x: Int, weight: Float): Int {
    fun channel(index: Int) = (this[x * CHANNELS + index] * weight + 0.5f).toInt().coerceIn(0, 255)
    return (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
}

private fun BufferedImage.pixels(): IntArray = (raster.dataBuffer as DataBufferInt).data
