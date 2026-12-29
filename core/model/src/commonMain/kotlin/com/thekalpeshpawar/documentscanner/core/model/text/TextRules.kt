package com.thekalpeshpawar.documentscanner.core.model.text

/** Unicode-aware counting, truncation and case folding for user-visible names. */
object TextRules {

    /** Number of Unicode code points in [text]; a surrogate pair counts once. */
    fun codePointCount(text: String): Int {
        var count = 0
        var index = 0
        while (index < text.length) {
            index += codePointLengthAt(text, index)
            count++
        }
        return count
    }

    /**
     * Shortens [text] to at most [maxCodePoints] code points without splitting a surrogate pair,
     * a joined emoji sequence, or a base character from its combining marks.
     */
    fun truncate(text: String, maxCodePoints: Int): String {
        require(maxCodePoints >= 0) { "maxCodePoints must not be negative" }
        val boundaries = codePointBoundaries(text)
        if (boundaries.size - 1 <= maxCodePoints) return text
        var cut = maxCodePoints
        while (cut > 0 && !isClusterBoundary(text, boundaries, cut)) cut--
        return text.substring(0, boundaries[cut])
    }

    /** Case-insensitive comparison key, for example `"Bills"` and `"BILLS"` share one key. */
    fun foldCase(text: String): String = text.uppercase().lowercase()

    private fun codePointLengthAt(text: String, index: Int): Int =
        if (text[index].isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()) 2 else 1

    private fun codePointBoundaries(text: String): List<Int> {
        val boundaries = mutableListOf(0)
        var index = 0
        while (index < text.length) {
            index += codePointLengthAt(text, index)
            boundaries += index
        }
        return boundaries
    }

    private fun codePointAt(text: String, index: Int): Int {
        val high = text[index]
        return if (codePointLengthAt(text, index) == 2) {
            ((high.code - 0xD800) shl 10) + (text[index + 1].code - 0xDC00) + 0x10000
        } else {
            high.code
        }
    }

    private fun isClusterBoundary(text: String, boundaries: List<Int>, cut: Int): Boolean {
        val before = codePointAt(text, boundaries[cut - 1])
        val after = codePointAt(text, boundaries[cut])
        return before != ZERO_WIDTH_JOINER && !isExtending(text, boundaries[cut], after)
    }

    private fun isExtending(text: String, index: Int, codePoint: Int): Boolean =
        codePoint == ZERO_WIDTH_JOINER ||
            codePoint in VARIATION_SELECTORS ||
            codePoint in SKIN_TONE_MODIFIERS ||
            codePoint in EMOJI_TAGS ||
            (codePoint < 0x10000 && text[index].category in COMBINING_CATEGORIES)

    private const val ZERO_WIDTH_JOINER = 0x200D
    private val VARIATION_SELECTORS = 0xFE00..0xFE0F
    private val SKIN_TONE_MODIFIERS = 0x1F3FB..0x1F3FF
    private val EMOJI_TAGS = 0xE0020..0xE007F
    private val COMBINING_CATEGORIES = setOf(
        CharCategory.NON_SPACING_MARK,
        CharCategory.COMBINING_SPACING_MARK,
        CharCategory.ENCLOSING_MARK,
    )
}
