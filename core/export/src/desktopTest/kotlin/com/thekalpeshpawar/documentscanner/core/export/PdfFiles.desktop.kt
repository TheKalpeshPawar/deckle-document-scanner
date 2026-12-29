package com.thekalpeshpawar.documentscanner.core.export

import okio.Path
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.PDFRenderer

actual fun shownPages(path: Path): List<ShownPage> = Loader.loadPDF(path.toFile()).use { document ->
    val renderer = PDFRenderer(document)
    List(document.numberOfPages) { index ->
        val image = renderer.renderImage(index, 0.25f)
        val colors = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        ShownPage(image.width, image.height, IntArray(colors.size) { colors[it] and 0xFFFFFF })
    }
}
