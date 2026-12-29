package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad

/**
 * Draws pages with all of their edits. A page without a de-skewed image is drawn from its original and its crop.
 * Callers run [render] through the `PageScheduler`.
 */
interface PageRenderer {
    /** Size of the finished [page] in full resolution. */
    suspend fun size(page: Page): Result<PixelSize, DataError.Local>

    /** Memory that [render] needs for the same arguments. */
    suspend fun load(page: Page, maxEdge: Int? = null): Result<ImageLoad, DataError.Local>

    /** The finished [page] with its longer edge at most [maxEdge] pixels, or in full resolution when null. */
    suspend fun render(page: Page, maxEdge: Int? = null): Result<DecodedImage, DataError.Local>
}
