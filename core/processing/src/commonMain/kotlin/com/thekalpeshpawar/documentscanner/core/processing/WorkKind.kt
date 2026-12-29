package com.thekalpeshpawar.documentscanner.core.processing

/** Kind of work done on a page. */
enum class WorkKind(
    /** True when the user does not wait for the result; other work starts first. */
    val isBackground: Boolean = false,
    /** True when it runs for every added page without a further action of the user. */
    val isAutomatic: Boolean = false,
) {
    DETECTION(isAutomatic = true),
    WARP(isAutomatic = true),
    PREVIEW,
    OCR(isBackground = true, isAutomatic = true),
    EXPORT,
}
