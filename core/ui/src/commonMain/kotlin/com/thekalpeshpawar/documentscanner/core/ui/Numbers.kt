package com.thekalpeshpawar.documentscanner.core.ui

/** This count with its thousands separated, for example "1,250". */
fun Int.toGroupedString(): String {
    val digits = toString().removePrefix("-")
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return if (this < 0) "-$grouped" else grouped
}
