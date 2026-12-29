package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap

/** Longest edge of a thumbnail in pixels. */
private const val THUMBNAIL_MAX_EDGE = 256

/** Loads small finished pages for the page strip. */
class PageThumbnails(private val previews: PagePreviews) {
    /** The finished [page] in thumbnail size, or null when it cannot be read. */
    suspend fun load(page: Page): ImageBitmap? = previews.load(page, THUMBNAIL_MAX_EDGE).getOrNull()?.toImageBitmap()
}
