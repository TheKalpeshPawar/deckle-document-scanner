package com.thekalpeshpawar.documentscanner.core.ocr

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage

/** Reasons the text of a page is not recognised. */
enum class OcrError : Error {
    /** The image of the page cannot be read. */
    PAGE_UNREADABLE,

    /** The recognition itself failed; another attempt may work. */
    RECOGNITION_FAILED,
}

/** Recognises printed English and Hindi text on this device, without a connection. */
interface OcrEngine {
    /** The text in [image], line by line; it is empty when there is none. */
    suspend fun recognize(image: DecodedImage): Result<String, OcrError>
}
