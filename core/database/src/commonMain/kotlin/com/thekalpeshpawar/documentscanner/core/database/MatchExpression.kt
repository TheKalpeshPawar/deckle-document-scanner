package com.thekalpeshpawar.documentscanner.core.database

/**
 * Search expression for text typed by the user, or null when it has no letter or digit.
 * Every word must occur, and each may be the start of a longer word: `gst inv` becomes `"gst"* "inv"*`.
 */
fun matchExpression(query: String): String? = query
    .split(Regex("[\\s\\p{Cntrl}]+"))
    .filter { word -> word.any(Char::isLetterOrDigit) }
    .joinToString(" ") { word -> "\"${word.replace("\"", "\"\"")}\"*" }
    .ifEmpty { null }
