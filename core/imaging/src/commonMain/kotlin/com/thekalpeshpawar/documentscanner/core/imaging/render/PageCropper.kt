package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Creates the de-skewed image of a page. */
class PageCropper(
    private val renderer: PageRenderer,
    private val images: PageImageStore,
    private val scheduler: PageScheduler,
) {
    /**
     * Saves the part of the original of [page] inside [quad] as a de-skewed image without other edits.
     * The page itself is not changed. A failed or cancelled call leaves no file.
     */
    suspend fun crop(page: Page, quad: CropQuad): Result<ImageRef, DataError.Local> {
        val cropped = page.copy(cropQuad = quad, warped = null, transform = PageTransform())
        val load = when (val result = renderer.load(cropped)) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        var saved: ImageRef? = null
        try {
            return scheduler.run(WorkKind.WARP, load) {
                when (val image = renderer.render(cropped)) {
                    is Result.Error -> image
                    is Result.Success -> withContext(NonCancellable) {
                        images.saveWarped(page.id, image.data).onSuccess { saved = it }
                    }
                }
            }
        } catch (cancellation: CancellationException) {
            saved?.let { withContext(NonCancellable) { images.delete(listOf(it)) } }
            throw cancellation
        }
    }
}
