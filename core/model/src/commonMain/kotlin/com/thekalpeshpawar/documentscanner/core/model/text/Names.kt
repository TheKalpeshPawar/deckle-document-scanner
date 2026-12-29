package com.thekalpeshpawar.documentscanner.core.model.text

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.map
import kotlinx.datetime.LocalDateTime
import kotlin.jvm.JvmInline

/** Reasons a name typed by the user is rejected. */
enum class NameError : Error {
    /** Nothing is left after trimming whitespace and invisible characters. */
    EMPTY,

    /** Longer than [NameRules.MAX_LENGTH] code points after trimming. */
    TOO_LONG,

    /** Contains a control character such as a line break or tab. */
    CONTAINS_CONTROL_CHARACTER,
}

/** Validation of document names. */
object NameRules {
    /** Maximum length of a name, in Unicode code points. */
    const val MAX_LENGTH = 255

    /** Trims [raw] and checks it against the name rules, returning the trimmed name. */
    fun normalize(raw: String): Result<String, NameError> {
        val trimmed = raw.trim { it.isWhitespace() || it.category == CharCategory.FORMAT }
        return when {
            trimmed.isEmpty() -> Result.Error(NameError.EMPTY)
            trimmed.any { it.category == CharCategory.CONTROL } -> Result.Error(NameError.CONTAINS_CONTROL_CHARACTER)
            TextRules.codePointCount(trimmed) > MAX_LENGTH -> Result.Error(NameError.TOO_LONG)
            else -> Result.Success(trimmed)
        }
    }
}

/** Validated name of a document; documents may share a name. */
@JvmInline
value class DocumentName private constructor(val value: String) {
    companion object {
        /** Validates [raw] as a document name. */
        fun create(raw: String): Result<DocumentName, NameError> = NameRules.normalize(raw).map(::DocumentName)

        /** Name given to a new document, for example `"Scan 2026-12-22 14:05"`. */
        fun default(createdAt: LocalDateTime): DocumentName {
            val date = "${createdAt.year.pad(4)}-${createdAt.month.ordinal.plus(1).pad(2)}-${createdAt.day.pad(2)}"
            val time = "${createdAt.hour.pad(2)}:${createdAt.minute.pad(2)}"
            return DocumentName("Scan $date $time")
        }

        private fun Int.pad(width: Int): String = toString().padStart(width, '0')
    }
}
