package com.thekalpeshpawar.documentscanner.core.drive

import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.SYSTEM
import okio.use

/** Content of an upload that can be read from any position. */
interface UploadContent {
    /** Type of the content, for example `"application/pdf"`. */
    val mimeType: String

    /** Number of bytes, at least one. */
    @Throws(IOException::class)
    fun size(): Long

    /** Reads exactly [count] bytes from position [offset]. */
    @Throws(IOException::class)
    fun read(offset: Long, count: Int): ByteArray
}

/** The file at [path] as upload content. */
class FileUploadContent(
    private val path: Path,
    override val mimeType: String,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : UploadContent {
    override fun size(): Long = fileSystem.metadata(path).size ?: throw IOException("The size is unknown")

    override fun read(offset: Long, count: Int): ByteArray = fileSystem.openReadOnly(path).use { file ->
        val bytes = Buffer()
        file.source(offset).use { source ->
            while (bytes.size < count) {
                if (source.read(bytes, count - bytes.size) == -1L) throw IOException("The file is too short")
            }
        }
        bytes.readByteArray()
    }
}

/** [bytes] in memory as upload content. */
class BytesUploadContent(private val bytes: ByteArray, override val mimeType: String) : UploadContent {
    override fun size(): Long = bytes.size.toLong()

    override fun read(offset: Long, count: Int): ByteArray = bytes.copyOfRange(offset.toInt(), offset.toInt() + count)
}
