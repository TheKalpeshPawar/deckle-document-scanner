package com.thekalpeshpawar.documentscanner.core.model.ocr

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result

/** A requested OCR transition that is not allowed from the current state. */
data class InvalidOcrTransition(val from: OcrState, val action: String) : Error

/** Text recognition state of one page. */
sealed interface OcrState {
    /** Waiting to be recognised. */
    data object Pending : OcrState

    /** Being recognised now. */
    data object Running : OcrState

    /** Recognised; [text] may be empty when the page has no text. */
    data class Done(val text: String) : OcrState

    /** Recognition failed; the page stays usable and can be retried. */
    data object Failed : OcrState

    /** Starts recognition of a pending page. */
    fun start(): Result<OcrState, InvalidOcrTransition> =
        if (this == Pending) Result.Success(Running) else Result.Error(InvalidOcrTransition(this, "start"))

    /** Records the recognised [text] of a running page. */
    fun complete(text: String): Result<OcrState, InvalidOcrTransition> =
        if (this == Running) Result.Success(Done(text)) else Result.Error(InvalidOcrTransition(this, "complete"))

    /** Records a failed recognition of a running page. */
    fun fail(): Result<OcrState, InvalidOcrTransition> =
        if (this == Running) Result.Success(Failed) else Result.Error(InvalidOcrTransition(this, "fail"))

    /** Returns a running page to pending, for example after the process was killed mid-recognition. */
    fun interrupt(): Result<OcrState, InvalidOcrTransition> =
        if (this == Running) Result.Success(Pending) else Result.Error(InvalidOcrTransition(this, "interrupt"))

    /** Queues a failed page for another attempt. */
    fun retry(): Result<OcrState, InvalidOcrTransition> =
        if (this == Failed) Result.Success(Pending) else Result.Error(InvalidOcrTransition(this, "retry"))

    companion object {
        /** State of a page received from Drive: done with the synced [text], or pending when none was synced. */
        fun fromSynced(text: String?): OcrState = if (text != null) Done(text) else Pending
    }
}
