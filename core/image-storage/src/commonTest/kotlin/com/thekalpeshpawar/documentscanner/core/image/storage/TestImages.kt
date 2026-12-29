package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import okio.Buffer

/** An image whose pixels are the opaque RGB colours that [color] returns, for example `0xFF0000`. */
expect fun imageOf(width: Int, height: Int, color: (x: Int, y: Int) -> Int): DecodedImage

/** RGB colour of one pixel. */
expect fun DecodedImage.colorAt(x: Int, y: Int): Int

/** Saves the file content [bytes] as the original of [page]. */
suspend fun PageImageStore.saveOriginal(page: PageId, bytes: ByteArray): Result<ImageRef, DataError.Local> =
    saveOriginal(page, Buffer().write(bytes))

/** A PNG file with one fully transparent pixel. */
val transparentPng: ByteArray = (
    "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d49444154789c6360" +
        "606060000000050001a5f645400000000049454e44ae426082"
    ).hexToByteArray()

/** A lossless WebP file of 60 by 40 pixels: red top left, green top right, blue bottom left, white bottom right. */
val cornersWebp: ByteArray = (
    "5249464640000000574542505650384c340000002f3bc009001f201048de1f3a8df9171014fc1fddfc47640f40512" +
        "4a911266f89a8c3c191ac009e11fd9f80c4c1f8380857e3e300"
    ).hexToByteArray()

/** A BMP file of 2 by 2 pixels with the colours of [cornersWebp]. */
val cornersBmp: ByteArray = (
    "424d460000000000000036000000280000000200000002000000010018000000000010000000c40e0000c40e0000" +
        "0000000000000000ff0000ffffff00000000ff00ff000000"
    ).hexToByteArray()

/** A readable GIF file, which is not a supported format. */
val gif: ByteArray = (
    "47494638376102000200810000ffffff00ff00ff00000000ff2c000000000200020000080700050418002020003b"
    ).hexToByteArray()

/** Start of a HEIC file. */
val heicStart: ByteArray = byteArrayOf(0, 0, 0, 24) + "ftypheic".encodeToByteArray() + ByteArray(12)

/** Inserts an EXIF segment with [orientation] after the start of a JPEG file. */
fun ByteArray.withExifOrientation(orientation: Int, isLittleEndian: Boolean = false): ByteArray {
    fun number(value: Int, size: Int) = ByteArray(size) { index ->
        (value shr (8 * if (isLittleEndian) index else size - 1 - index)).toByte()
    }
    val tiff = (if (isLittleEndian) "II" else "MM").encodeToByteArray() + number(42, 2) + number(8, 4) +
        number(1, 2) + number(0x0112, 2) + number(3, 2) + number(1, 4) + number(orientation, 2) + number(0, 2) + number(0, 4)
    val content = "Exif".encodeToByteArray() + byteArrayOf(0, 0) + tiff
    val length = content.size + 2
    val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + content
    return copyOfRange(0, 2) + segment + copyOfRange(2, size)
}
