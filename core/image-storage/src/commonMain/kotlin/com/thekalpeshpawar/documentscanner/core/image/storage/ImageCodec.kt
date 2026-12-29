package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import okio.Path

/** JPEG quality of de-skewed images, from 0 to 100. */
internal const val WARPED_JPEG_QUALITY = 95

/** Size of the image in [file] as it is stored, before it is turned upright, or null when it is not a readable image. */
internal expect fun readImageSize(file: Path): PixelSize?

/**
 * Decodes [file] and turns it upright as [orientation] says, with its longer edge at most [maxEdge] pixels.
 * Returns null when it is not a readable image.
 */
internal expect fun decodeImage(file: Path, orientation: ExifOrientation, maxEdge: Int?): DecodedImage?

/** Encodes [image] as a JPEG file without metadata. */
internal expect fun encodeJpeg(image: DecodedImage, quality: Int): ByteArray

/** Factor that shrinks an image of [width] by [height] pixels to [maxEdge]; it is 1 when the image already fits. */
internal fun scaleToFit(width: Int, height: Int, maxEdge: Int?): Double =
    if (maxEdge == null) 1.0 else minOf(1.0, maxEdge.toDouble() / maxOf(width, height))
