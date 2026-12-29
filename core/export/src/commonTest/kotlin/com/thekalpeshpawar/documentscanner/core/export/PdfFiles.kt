package com.thekalpeshpawar.documentscanner.core.export

import okio.Path

/** One page of a PDF file as a reader shows it. */
class ShownPage(
    val width: Int,
    val height: Int,
    /** RGB colours row by row. */
    val colors: IntArray,
) {
    /** Colour at a place given as fractions of the page. */
    fun at(across: Double, down: Double): Int = colors[(down * height).toInt() * width + (across * width).toInt()]
}

/** Opens the PDF file at [path] with a reader of the platform and draws every page. */
expect fun shownPages(path: Path): List<ShownPage>
