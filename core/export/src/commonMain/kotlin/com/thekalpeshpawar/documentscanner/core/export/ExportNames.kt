package com.thekalpeshpawar.documentscanner.core.export

import okio.ByteString.Companion.encodeUtf8

/** Most bytes of a file name that all file systems accept. */
private const val MAX_NAME_BYTES = 255

/** Names that Windows reserves for devices. */
private val reservedNames = setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }

/** Names of exported files, which are valid on Android, Linux, macOS and Windows. */
object ExportNames {
    /** Name of the PDF file of the document [name], for example "Bill.pdf". */
    fun pdf(name: String): String = fileName(name, ".pdf")

    /** Name of the image of page [number] of [pageCount], for example "Bill 03.jpg"; the names sort in page order. */
    fun image(name: String, number: Int, pageCount: Int): String =
        fileName(name, " ${number.toString().padStart(pageCount.toString().length, '0')}.jpg")

    private fun fileName(name: String, ending: String): String {
        val allowed = name.map { if (it < ' ' || it == '\u007F' || it in "/\\:*?\"<>|") '_' else it }.joinToString("")
        val trimmed = allowed.trim().trimStart('.').shortenedTo(MAX_NAME_BYTES - ending.length).trimEnd(' ', '.')
        val isReserved = trimmed.substringBefore('.').trim().uppercase() in reservedNames
        return (if (isReserved) "_$trimmed" else trimmed).ifEmpty { "Document" } + ending
    }
}

/** The start of this text that has at most [maxBytes] bytes in UTF-8, without half characters. */
private fun String.shortenedTo(maxBytes: Int): String {
    var bytes = 0
    var end = 0
    while (end < length) {
        val step = if (this[end].isHighSurrogate() && getOrNull(end + 1)?.isLowSurrogate() == true) 2 else 1
        bytes += substring(end, end + step).encodeUtf8().size
        if (bytes > maxBytes) break
        end += step
    }
    return substring(0, end)
}
