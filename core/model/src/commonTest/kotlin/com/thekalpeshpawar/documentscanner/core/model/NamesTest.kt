package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEqualTo
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.text.NameError
import com.thekalpeshpawar.documentscanner.core.model.text.NameRules
import com.thekalpeshpawar.documentscanner.core.model.text.TextRules
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test

class NamesTest {

    @Test
    fun `names that are empty after trimming are rejected`() {
        listOf("", "   ", "\n\t ", "\u200B", "\uFEFF", " \u200B\u202E ").forEach { raw ->
            assertThat(NameRules.normalize(raw).errorValue(), name = "raw=${raw.map { it.code }}").isEqualTo(NameError.EMPTY)
        }
    }

    @Test
    fun `surrounding whitespace is trimmed and inner spaces are kept`() {
        assertThat(NameRules.normalize("  Bank  statement \n").successValue()).isEqualTo("Bank  statement")
    }

    @Test
    fun `control characters inside a name are rejected`() {
        listOf("a\nb", "a\tb", "a\u0000b").forEach { raw ->
            assertThat(NameRules.normalize(raw).errorValue(), name = "raw=$raw").isEqualTo(NameError.CONTAINS_CONTROL_CHARACTER)
        }
    }

    @Test
    fun `length is counted in code points at the limit`() {
        val emoji = "😀".repeat(NameRules.MAX_LENGTH)
        assertThat(NameRules.normalize(emoji).successValue()).isEqualTo(emoji)
        assertThat(NameRules.normalize("a".repeat(NameRules.MAX_LENGTH + 1)).errorValue()).isEqualTo(NameError.TOO_LONG)
    }

    @Test
    fun `non-Latin scripts are valid names`() {
        assertThat(DocumentName.create("बैंक विवरण").successValue().value).isEqualTo("बैंक विवरण")
    }

    @Test
    fun `case folding matches expanding letters and mixed case but not different words`() {
        assertThat(TextRules.foldCase("Straße")).isEqualTo(TextRules.foldCase("STRASSE"))
        assertThat(TextRules.foldCase("Invoice")).isEqualTo(TextRules.foldCase("iNVOICE"))
        assertThat(TextRules.foldCase("Invoice")).isNotEqualTo(TextRules.foldCase("Invoices"))
    }

    @Test
    fun `truncation never splits a joined emoji, a modifier, a mark or a surrogate pair`() {
        val family = "👨‍👩‍👧‍👦"
        assertThat(TextRules.truncate("ab$family", 4)).isEqualTo("ab")
        assertThat(TextRules.truncate("a👍🏽", 2)).isEqualTo("a")
        assertThat(TextRules.truncate("ae\u0301", 2)).isEqualTo("a")
        assertThat(TextRules.truncate("a😀b", 2)).isEqualTo("a😀")
        assertThat(TextRules.truncate("abc", 5)).isEqualTo("abc")
    }

    @Test
    fun `default name pads every date and time field`() {
        val name = DocumentName.default(LocalDateTime(2026, 1, 5, 9, 7))
        assertThat(name.value).isEqualTo("Scan 2026-01-05 09:07")
    }

    @Test
    fun `default name handles the last minute of a leap year`() {
        assertThat(DocumentName.default(LocalDateTime(2028, 12, 31, 23, 59)).value).isEqualTo("Scan 2028-12-31 23:59")
    }
}
