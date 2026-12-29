package com.thekalpeshpawar.documentscanner.core.image.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import java.io.ByteArrayOutputStream
import okio.Path

internal actual fun readImageSize(file: Path): PixelSize? = readBounds(file)?.let { PixelSize(it.outWidth, it.outHeight) }

internal actual fun decodeImage(file: Path, orientation: ExifOrientation, maxEdge: Int?): DecodedImage? {
    val bounds = readBounds(file) ?: return null
    val reduction = 1 / scaleToFit(bounds.outWidth, bounds.outHeight, maxEdge)
    val options = BitmapFactory.Options().apply {
        inSampleSize = reduction.toInt().takeHighestOneBit()
        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }
    val bitmap = BitmapFactory.decodeFile(file.toString(), options) ?: return null
    val scale = scaleToFit(bitmap.width, bitmap.height, maxEdge).toFloat()
    val matrix = Matrix().apply {
        postScale(if (orientation.isMirrored) -scale else scale, scale)
        postRotate(orientation.quarterTurns * 90f)
    }
    return DecodedImage(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).onWhite())
}

internal actual fun encodeJpeg(image: DecodedImage, quality: Int): ByteArray =
    ByteArrayOutputStream().also { image.bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

/** Size of the image in [file], or null when it cannot be read. */
private fun readBounds(file: Path): BitmapFactory.Options? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.toString(), options)
    return options.takeIf { it.outWidth > 0 && it.outHeight > 0 }
}

/** This bitmap with transparent areas filled in white. */
private fun Bitmap.onWhite(): Bitmap {
    if (!hasAlpha()) return this
    val opaque = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(opaque).apply {
        drawColor(Color.WHITE)
        drawBitmap(this@onWhite, 0f, 0f, null)
    }
    opaque.setHasAlpha(false)
    return opaque
}
