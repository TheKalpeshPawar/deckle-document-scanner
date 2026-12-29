package com.thekalpeshpawar.documentscanner.core.export

import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.math.roundToInt
import okio.BufferedSink
import okio.Source

/** Longer edge of every page in points, the one of an A4 sheet. */
private const val LONG_EDGE = 841.89

/** Smallest page edge in points that readers accept. */
private const val SHORTEST_EDGE = 3.0

private const val CATALOG = 1
private const val PAGE_TREE = 2
private const val INFO = 3

/** Number of the first object that belongs to a page. */
internal const val FIRST_PAGE_OBJECT = 4

/** A page, its content and its image. */
internal const val OBJECTS_PER_PAGE = 3

/** JPEG image that fills one page. */
internal class PdfImage(
    val width: Int,
    val height: Int,
    val isGray: Boolean,
    /** Size of the JPEG file in bytes. */
    val byteCount: Long,
)

/** Writes a PDF file of JPEG pages to [sink], one page after the other. The only metadata is its [title]. */
internal class PdfWriter(private val sink: BufferedSink, private val title: String) {
    /** Bytes written so far. */
    private var position = 0L

    /** Position of each object by its number; the first entry is not used. */
    private val offsets = mutableListOf(0L, 0L, 0L, 0L)

    private val pageCount get() = (offsets.size - FIRST_PAGE_OBJECT) / OBJECTS_PER_PAGE

    init {
        text("%PDF-1.4\n%")
        sink.write(byteArrayOf(-30, -29, -49, -45))
        position += 4
        text("\n")
    }

    /** Adds a page that shows [image], whose file is [content], turned by [rotation] in the reader. */
    fun addPage(image: PdfImage, rotation: Rotation, content: Source) {
        val number = offsets.size
        val scale = LONG_EDGE / maxOf(image.width, image.height)
        val width = (image.width * scale).coerceAtLeast(SHORTEST_EDGE).toPoints()
        val height = (image.height * scale).coerceAtLeast(SHORTEST_EDGE).toPoints()
        val drawing = "q $width 0 0 $height 0 0 cm /Im0 Do Q"
        repeat(OBJECTS_PER_PAGE) { offsets += 0 }
        write(
            number,
            "<< /Type /Page /Parent $PAGE_TREE 0 R /MediaBox [0 0 $width $height] /Rotate ${rotation.degrees} " +
                "/Resources << /XObject << /Im0 ${number + 2} 0 R >> >> /Contents ${number + 1} 0 R >>",
        )
        write(number + 1, "<< /Length ${drawing.length} >>\nstream\n$drawing\nendstream")
        start(number + 2)
        text(
            "<< /Type /XObject /Subtype /Image /Width ${image.width} /Height ${image.height} " +
                "/ColorSpace /${if (image.isGray) "DeviceGray" else "DeviceRGB"} /BitsPerComponent 8 " +
                "/Filter /DCTDecode /Length ${image.byteCount} >>\nstream\n",
        )
        val written = sink.writeAll(content)
        check(written == image.byteCount) { "The image has $written bytes instead of ${image.byteCount}" }
        position += written
        text("\nendstream\nendobj\n")
    }

    /** Writes the end of the file. */
    fun finish() {
        val pages = List(pageCount) { "${FIRST_PAGE_OBJECT + it * OBJECTS_PER_PAGE} 0 R" }
        write(CATALOG, "<< /Type /Catalog /Pages $PAGE_TREE 0 R >>")
        write(PAGE_TREE, "<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ")}] >>")
        write(INFO, "<< /Title <${title.toPdfHex()}> >>")
        val table = position
        text("xref\n0 ${offsets.size}\n0000000000 65535 f \n")
        offsets.drop(1).forEach { text("${it.toString().padStart(10, '0')} 00000 n \n") }
        text("trailer\n<< /Size ${offsets.size} /Root $CATALOG 0 R /Info $INFO 0 R >>\nstartxref\n$table\n%%EOF\n")
        sink.flush()
    }

    private fun write(number: Int, content: String) {
        start(number)
        text("$content\nendobj\n")
    }

    private fun start(number: Int) {
        offsets[number] = position
        text("$number 0 obj\n")
    }

    /** Writes [text], which contains only ASCII characters. */
    private fun text(text: String) {
        sink.writeUtf8(text)
        position += text.length
    }
}

/** This length with two decimals, for example "595.28". */
private fun Double.toPoints(): String {
    val hundredths = (this * 100).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
}

/** This text in UTF-16 with a byte order mark, as hexadecimal digits. */
private fun String.toPdfHex(): String = "FEFF" + map { it.code.toString(16).uppercase().padStart(4, '0') }.joinToString("")
