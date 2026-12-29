package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlin.uuid.Uuid
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.ForwardingSource
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.Source
import okio.buffer
import okio.use

/** [PageImageStore] with one folder per page below [root], for example `pages/3f2c/original.jpg`. */
class FilePageImageStore(
    private val root: Path,
    private val dispatchers: DispatcherProvider,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : PageImageStore {
    override suspend fun saveOriginal(page: PageId, content: Source): Result<ImageRef, DataError.Local> = files {
        val existing = fileSystem.listOrNull(root / PAGES / page.value).orEmpty()
        try {
            PickedContent(content).buffer().use { source ->
                val format = ImageFormat.of(source.peekStart(FORMAT_BYTES))
                when {
                    existing.any { it.name.startsWith("$ORIGINAL.") } -> Result.Error(DataError.Local.UNKNOWN)
                    format == null -> Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
                    else -> writeReadable(page, "$ORIGINAL.${format.extension}", source)
                }
            }
        } catch (exception: UnreadableContentException) {
            Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
        }
    }

    override suspend fun saveWarped(page: PageId, image: DecodedImage): Result<ImageRef, DataError.Local> {
        val bytes = withContext(dispatchers.default) { encodeJpeg(image, WARPED_JPEG_QUALITY) }
        return files { Result.Success(write(page, "warped-${Uuid.random()}.jpg") { write(bytes) }) }
    }

    override suspend fun size(image: ImageRef): Result<PixelSize, DataError.Local> = files {
        when (val orientation = orientationOf(image)) {
            is Result.Error -> orientation
            is Result.Success -> readImageSize(image.toPath())
                ?.let { Result.Success(if (orientation.data.isSideways) PixelSize(it.height, it.width) else it) }
                ?: Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
        }
    }

    override suspend fun load(image: ImageRef, maxEdge: Int?): Result<DecodedImage, DataError.Local> {
        return when (val orientation = files { orientationOf(image) }) {
            is Result.Error -> orientation
            is Result.Success -> withContext(dispatchers.default) {
                decodeImage(image.toPath(), orientation.data, maxEdge)?.let { Result.Success(it) }
                    ?: Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
            }
        }
    }

    override suspend fun plainJpeg(image: ImageRef): Result<PageJpeg?, DataError.Local> = files {
        when (val orientation = orientationOf(image)) {
            is Result.Error -> orientation
            is Result.Success ->
                Result.Success(if (orientation.data == ExifOrientation.NORMAL) plainJpegOf(fileSystem.read(image.toPath()) { readByteArray() }) else null)
        }
    }

    override suspend fun delete(images: List<ImageRef>): EmptyResult<DataError.Local> {
        val results = images.map { image ->
            files {
                remove(image.toPath())
                Result.Success(Unit)
            }
        }
        return results.firstOrNull { it is Result.Error } ?: Result.Success(Unit)
    }

    private fun orientationOf(image: ImageRef): Result<ExifOrientation, DataError.Local> {
        val path = image.toPath()
        if (!fileSystem.exists(path)) return Result.Error(DataError.Local.NOT_FOUND)
        return Result.Success(fileSystem.read(path) { ExifOrientation.ofJpeg(peekStart(METADATA_BYTES)) })
    }

    /** Copies [source] to a new file, and removes it again when it is not a readable image. */
    private fun writeReadable(page: PageId, name: String, source: BufferedSource): Result<ImageRef, DataError.Local> {
        val image = write(page, name) { writeAll(source) }
        if (readImageSize(image.toPath()) != null) return Result.Success(image)
        remove(image.toPath())
        return Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
    }

    /** Writes a complete file or nothing. */
    private fun write(page: PageId, name: String, content: BufferedSink.() -> Unit): ImageRef {
        val folder = root / PAGES / page.value
        val partial = folder / "$name.partial"
        fileSystem.createDirectories(folder)
        try {
            fileSystem.write(partial) { content() }
            fileSystem.atomicMove(partial, folder / name)
        } catch (failure: Throwable) {
            try {
                remove(partial)
            } catch (cleanup: IOException) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
        return ImageRef("$PAGES/${page.value}/$name")
    }

    /** Deletes the file at [path], and its folder when it was the last file. */
    private fun remove(path: Path) {
        fileSystem.delete(path)
        path.parent?.let { if (fileSystem.listOrNull(it)?.isEmpty() == true) fileSystem.delete(it) }
    }

    private suspend fun <T> files(block: () -> Result<T, DataError.Local>): Result<T, DataError.Local> =
        withContext(dispatchers.io) { fileResult(block) }

    private fun ImageRef.toPath(): Path = root / path.toPath()

    private companion object {
        /** Folder below the root that holds the page folders. */
        const val PAGES = "pages"

        /** File name of an original without its extension. */
        const val ORIGINAL = "original"

        /** Bytes at the start of a file that show its format. */
        const val FORMAT_BYTES = 16L

        /** Bytes at the start of a file that are searched for the orientation. */
        const val METADATA_BYTES = 256L * 1024
    }
}

/** At most the first [count] bytes of this source, without consuming them. */
private fun BufferedSource.peekStart(count: Long): ByteArray {
    request(count)
    return peek().readByteArray(minOf(count, buffer.size))
}

/** Reading the content that should be saved failed. */
private class UnreadableContentException(cause: IOException) : IOException("The content cannot be read", cause)

/** Tells failures of [content] apart from failures of the storage. */
private class PickedContent(content: Source) : ForwardingSource(content) {
    override fun read(sink: Buffer, byteCount: Long): Long =
        try {
            super.read(sink, byteCount)
        } catch (exception: IOException) {
            throw UnreadableContentException(exception)
        }
}
