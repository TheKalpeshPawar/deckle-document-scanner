package com.thekalpeshpawar.documentscanner.core.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.model.search.HighlightedText
import kotlin.test.Test

class HighlightedTextTest {
    @Test
    fun rangesPointIntoTheCleanText() =
        assertThat(highlightedText("a \u0002bc\u0003 d \u0002e\u0003")).isEqualTo(HighlightedText("a bc d e", listOf(2..3, 7..7)))

    @Test
    fun textWithoutMarkersHasNoRanges() =
        assertThat(highlightedText("बिल")).isEqualTo(HighlightedText("बिल", emptyList()))
}
