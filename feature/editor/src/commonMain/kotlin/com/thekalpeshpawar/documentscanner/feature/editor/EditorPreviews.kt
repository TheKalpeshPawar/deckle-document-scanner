package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap

/** Finished page images for the editor. */
interface EditorPreviews {
    /** The finished [page] with its longer edge at most [maxEdge] pixels, or null when it cannot be read. */
    suspend fun load(page: Page, maxEdge: Int): ImageBitmap?

    /** True when the image of at least one of [pages] exists. */
    suspend fun isAnyReadable(pages: List<Page>): Boolean
}

/** [EditorPreviews] from the stored image files. */
class StoredEditorPreviews(private val previews: PagePreviews, private val images: PageImageStore) : EditorPreviews {
    override suspend fun load(page: Page, maxEdge: Int): ImageBitmap? = previews.load(page, maxEdge).getOrNull()?.toImageBitmap()

    override suspend fun isAnyReadable(pages: List<Page>): Boolean =
        pages.any { images.size(it.warped ?: it.original) is Result.Success }
}
