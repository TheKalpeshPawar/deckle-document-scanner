package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.ImageWriteParam
import javax.imageio.stream.FileImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.roundToInt
import okio.Path

internal actual fun readImageSize(file: Path): PixelSize? = read(file) { PixelSize(it.getWidth(0), it.getHeight(0)) }

/** Pixels read along each edge for one pixel of a small copy; pixels are skipped only when the image has more. */
private const val SAMPLES_PER_PIXEL = 4

internal actual fun decodeImage(file: Path, orientation: ExifOrientation, maxEdge: Int?): DecodedImage? = read(file) { reader ->
    val width = reader.getWidth(0)
    val height = reader.getHeight(0)
    val scale = scaleToFit(width, height, maxEdge)
    val step = (1 / scale / SAMPLES_PER_PIXEL).toInt().coerceIn(1, minOf(width, height))
    val source = reader.read(0, reader.defaultReadParam.apply { setSourceSubsampling(step, step, step / 2, step / 2) })
    val sized = if (scale == 1.0) {
        source
    } else {
        source.shrunkTo(
            (width * scale).roundToInt().coerceIn(1, source.width),
            (height * scale).roundToInt().coerceIn(1, source.height),
        )
    }
    DecodedImage(sized.upright(orientation))
}

internal actual fun encodeJpeg(image: DecodedImage, quality: Int): ByteArray {
    val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
    val bytes = ByteArrayOutputStream()
    try {
        MemoryCacheImageOutputStream(bytes).use { output ->
            writer.output = output
            val settings = writer.defaultWriteParam.apply {
                compressionMode = ImageWriteParam.MODE_EXPLICIT
                compressionQuality = quality / 100f
            }
            writer.write(null, IIOImage(image.image, null, null), settings)
        }
    } finally {
        writer.dispose()
    }
    return bytes.toByteArray()
}

/** Runs [block] with a reader for [file], or returns null when it is not a readable image. */
private fun <T> read(file: Path, block: (ImageReader) -> T): T? =
    FileImageInputStream(file.toFile()).use { input ->
        val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return null
        try {
            reader.input = input
            runCatching { block(reader) }.getOrNull()
        } finally {
            reader.dispose()
        }
    }

/** This image turned upright and drawn on white. */
private fun BufferedImage.upright(orientation: ExifOrientation): BufferedImage {
    if (orientation.quarterTurns == 0 && !orientation.isMirrored && type == BufferedImage.TYPE_INT_RGB) return this
    val result = BufferedImage(
        if (orientation.isSideways) height else width,
        if (orientation.isSideways) width else height,
        BufferedImage.TYPE_INT_RGB,
    )
    val transform = AffineTransform().apply {
        translate(result.width / 2.0, result.height / 2.0)
        quadrantRotate(orientation.quarterTurns)
        scale(if (orientation.isMirrored) -1.0 else 1.0, 1.0)
        translate(-width / 2.0, -height / 2.0)
    }
    result.createGraphics().apply {
        color = Color.WHITE
        fillRect(0, 0, result.width, result.height)
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        drawImage(this@upright, transform, null)
        dispose()
    }
    return result
}
