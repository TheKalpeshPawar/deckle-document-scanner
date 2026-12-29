package com.thekalpeshpawar.documentscanner.core.ocr

import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import kotlinx.coroutines.tasks.await

/** [OcrEngine] with the ML Kit model for Devanagari and Latin letters, which is part of the app. */
class MlKitOcrEngine : OcrEngine {
    private val recognizer by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }

    override suspend fun recognize(image: DecodedImage): Result<String, OcrError> = try {
        Result.Success(recognizer.process(InputImage.fromBitmap(image.bitmap, 0)).await().text.trim())
    } catch (exception: MlKitException) {
        appLogger("Ocr").w(exception) { "The text of a page was not recognised" }
        Result.Error(OcrError.RECOGNITION_FAILED)
    }
}
