package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test

class ScriptTextTest {
    @Test
    fun mixedTextWithOneDevanagariLetterIsDetected() = assertThat("GST बिल 2026".hasDevanagari()).isTrue()

    @Test
    fun devanagariDigitsAreDetected() = assertThat("२०२६".hasDevanagari()).isTrue()

    @Test
    fun otherIndicScriptIsNotDetected() = assertThat("বিল 🧾 ₹1,240".hasDevanagari()).isFalse()

    @Test
    fun emptyTextIsNotDetected() = assertThat("".hasDevanagari()).isFalse()
}
