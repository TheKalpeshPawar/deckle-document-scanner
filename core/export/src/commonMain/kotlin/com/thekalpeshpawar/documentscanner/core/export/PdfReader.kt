package com.thekalpeshpawar.documentscanner.core.export

import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import okio.FileHandle
import okio.FileSystem
import okio.Path
import okio.use

/** Bytes at the end of a file that contain the position of its object table. */
private const val END_BYTES = 64

/** Bytes that contain the description of a page or an image. */
private const val DESCRIPTION_BYTES = 512

/** Size of one line of the object table. */
private const val TABLE_LINE = 20

private val tablePosition = Regex("startxref\\n(\\d+)\\n%%EOF\\n$")
private val tableStart = Regex("^xref\\n0 (\\d+)\\n")
private val pageRotation = Regex("/Type /Page /.*/Rotate (\\d+) ")
private val imageStart = Regex("/Filter /DCTDecode /Length (\\d+) >>\\nstream\\n")

/** One page of a PDF file that this app has written. */
class PdfPage(
    /** The JPEG image that fills the page. */
    val image: ByteArray,
    /** Quarter turns that a reader applies to [image]. */
    val rotation: Rotation,
)

/** Takes the page images out of the PDF files that this app has written; other PDF files cannot be read. */
object PdfReader {
    /**
     * Calls [onPage] with each page of the file at [path], one after the other, until it returns false.
     * Returns the number of pages that were accepted, or null when the file is damaged or was written by another app.
     */
    suspend fun readPages(path: Path, fileSystem: FileSystem = FileSystem.SYSTEM, onPage: suspend (PdfPage) -> Boolean): Int? =
        fileSystem.openReadOnly(path).use { file ->
            val positions = pagePositions(file) ?: return null
            positions.forEachIndexed { index, (page, image) ->
                if (!onPage(readPage(file, page, image) ?: return null)) return index
            }
            positions.size
        }

    /** Positions of the description and the image of each page. */
    private fun pagePositions(file: FileHandle): List<Pair<Long, Long>>? {
        val size = file.size()
        val end = file.text(maxOf(0, size - END_BYTES), END_BYTES)
        val table = tablePosition.find(end)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it < size } ?: return null
        val text = file.text(table, (size - table).toInt())
        val start = tableStart.find(text) ?: return null
        val count = start.groupValues[1].toIntOrNull() ?: return null
        val pageCount = (count - FIRST_PAGE_OBJECT) / OBJECTS_PER_PAGE
        if (pageCount < 1 || text.length < start.value.length + count * TABLE_LINE) return null
        fun position(number: Int) = text.substring(start.value.length + number * TABLE_LINE).take(10).toLongOrNull()
        return List(pageCount) { index ->
            val page = FIRST_PAGE_OBJECT + index * OBJECTS_PER_PAGE
            (position(page) ?: return null) to (position(page + 2) ?: return null)
        }
    }

    private fun readPage(file: FileHandle, page: Long, image: Long): PdfPage? {
        val degrees = pageRotation.find(file.text(page, DESCRIPTION_BYTES))?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val start = imageStart.find(file.text(image, DESCRIPTION_BYTES)) ?: return null
        val length = start.groupValues[1].toIntOrNull() ?: return null
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = file.read(image + start.range.last + 1 + read, bytes, read, length - read)
            if (count < 0) return null
            read += count
        }
        return if (degrees % 90 == 0) PdfPage(bytes, Rotation.fromDegrees(degrees)) else null
    }

    /** At most [count] bytes from [position], with one character for each byte. */
    private fun FileHandle.text(position: Long, count: Int): String {
        val bytes = ByteArray(count)
        var read = 0
        while (read < count) {
            val step = read(position + read, bytes, read, count - read)
            if (step < 0) break
            read += step
        }
        return CharArray(read) { (bytes[it].toInt() and 0xFF).toChar() }.concatToString()
    }
}
