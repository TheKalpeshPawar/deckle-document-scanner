package com.thekalpeshpawar.documentscanner.core.ocr

import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.PSM_AUTO

/** Languages of the recognition, in the order Tesseract prefers them. */
private val languages = listOf("eng", "hin")

/** Assumed resolution of a page, which Tesseract uses to judge the size of letters. */
private const val PAGE_DPI = 260

/** [OcrEngine] with Tesseract; the language data and native libraries are unpacked below [folder]. */
class TesseractOcrEngine(private val folder: File) : OcrEngine {
    private val logger = appLogger("Ocr")

    /** Recognisers that are not in use; each one works on one image at a time. */
    private val idle = ConcurrentLinkedQueue<TessBaseAPI>()

    private val data: File by lazy(::unpackLanguages)

    override suspend fun recognize(image: DecodedImage): Result<String, OcrError> = withContext(Dispatchers.Default) {
        try {
            val recognizer = idle.poll() ?: open()
            val text = recognizer.textOf(image.image)
            idle += recognizer
            Result.Success(text)
        } catch (exception: IOException) {
            failed(exception)
        } catch (error: LinkageError) {
            failed(error)
        }
    }

    private fun failed(cause: Throwable): Result.Error<OcrError> {
        logger.w(cause) { "The text of a page was not recognised" }
        return Result.Error(OcrError.RECOGNITION_FAILED)
    }

    private fun open(): TessBaseAPI {
        val path = data.path
        if (System.getProperty(NATIVE_FOLDER) == null) System.setProperty(NATIVE_FOLDER, folder.resolve("native").path)
        val recognizer = TessBaseAPI()
        if (recognizer.Init(path, languages.joinToString("+")) != 0) throw IOException("Tesseract cannot read its language data")
        recognizer.SetPageSegMode(PSM_AUTO)
        return recognizer
    }

    private fun TessBaseAPI.textOf(image: BufferedImage): String {
        val pixels = image.grayPixels()
        SetImage(pixels, image.width, image.height, 1, image.width)
        SetSourceResolution(PAGE_DPI)
        val text = GetUTF8Text() ?: throw IOException("Tesseract returned no result")
        return try {
            text.getString(Charsets.UTF_8).trim()
        } finally {
            text.deallocate()
            Clear()
        }
    }

    /** Copies the language data out of the app, because Tesseract reads it from files. */
    private fun unpackLanguages(): File {
        val target = folder.resolve("tessdata").apply { mkdirs() }
        languages.map { "$it.traineddata" }.forEach { name ->
            val bytes = checkNotNull(javaClass.getResourceAsStream("/tessdata/$name")) { "$name is missing" }.use { it.readBytes() }
            val file = target.resolve(name)
            if (file.length() == bytes.size.toLong()) return@forEach
            val partial = target.resolve("$name.partial").apply { writeBytes(bytes) }
            Files.move(partial.toPath(), file.toPath(), REPLACE_EXISTING)
        }
        return target
    }

    private companion object {
        /** Property that tells the bindings where to unpack the native libraries. */
        const val NATIVE_FOLDER = "org.bytedeco.javacpp.cachedir"
    }
}

/** The brightness of every pixel, row by row, in memory that native code can read. */
private fun BufferedImage.grayPixels(): ByteBuffer {
    val pixels = ByteBuffer.allocateDirect(width * height)
    val row = IntArray(width)
    for (y in 0 until height) {
        getRGB(0, y, width, 1, row, 0, width)
        row.forEach { pixels.put(((it shr 16 and 0xFF) * 77 + (it shr 8 and 0xFF) * 150 + (it and 0xFF) * 29 shr 8).toByte()) }
    }
    return pixels.flip()
}
