package com.thekalpeshpawar.documentscanner.core.export

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import okio.Path

actual fun shownPages(path: Path): List<ShownPage> =
    PdfRenderer(ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)).use { document ->
        List(document.pageCount) { index ->
            document.openPage(index).use { page ->
                val bitmap = Bitmap.createBitmap(maxOf(page.width / 4, 1), maxOf(page.height / 4, 1), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val colors = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(colors, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                ShownPage(bitmap.width, bitmap.height, IntArray(colors.size) { colors[it] and 0xFFFFFF })
            }
        }
    }
