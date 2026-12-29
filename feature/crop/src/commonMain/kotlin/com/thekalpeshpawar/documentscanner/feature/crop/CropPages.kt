package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageCropper
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap
import kotlin.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Largest copy that is decoded for edge detection. */
private val detectionLoad = ImageLoad(width = 2048, height = 1536)

/** What the crop editor reads and saves. */
interface CropPages {
    suspend fun page(id: PageId): Result<Page, DataError.Local>

    /** Full size of the original photo of [page]. */
    suspend fun photoSize(page: Page): Result<PixelSize, DataError.Local>

    /** The original photo of [page] without edits, with its longer edge at most [maxEdge] pixels. */
    suspend fun photo(page: Page, maxEdge: Int): Result<ImageBitmap, DataError.Local>

    /** The corners found in the original photo of [page]; [CropQuad.FULL] when none are found. */
    suspend fun detect(page: Page): Result<CropQuad, DataError.Local>

    /** Saves the confirmed [quad] of [page], and the fine rotation and keystone of [transform]. */
    suspend fun save(page: Page, quad: CropQuad, transform: PageTransform): EmptyResult<DataError.Local>
}

/** [CropPages] on the stored documents and image files. */
class StoredCropPages(
    private val documents: DocumentRepository,
    private val images: PageImageStore,
    private val previews: PagePreviews,
    private val detector: QuadDetector,
    private val cropper: PageCropper,
    private val scheduler: PageScheduler,
    private val clock: Clock,
) : CropPages {
    override suspend fun page(id: PageId): Result<Page, DataError.Local> = documents.page(id)

    override suspend fun photoSize(page: Page): Result<PixelSize, DataError.Local> = images.size(page.original)

    override suspend fun photo(page: Page, maxEdge: Int): Result<ImageBitmap, DataError.Local> =
        previews.load(page.copy(cropQuad = CropQuad.FULL, warped = null, transform = PageTransform()), maxEdge)
            .map { it.toImageBitmap() }

    override suspend fun detect(page: Page): Result<CropQuad, DataError.Local> =
        scheduler.run(WorkKind.DETECTION, detectionLoad) { detector.detect(page.original) }

    override suspend fun save(page: Page, quad: CropQuad, transform: PageTransform): EmptyResult<DataError.Local> {
        if (page.warped != null && quad == page.cropQuad) return update(page) { it.straightened(transform) }
        return when (val warped = cropper.crop(page, quad)) {
            is Result.Error -> warped
            is Result.Success -> withContext(NonCancellable) {
                update(page) { it.withConfirmedCrop(quad, warped.data, clock.now()).straightened(transform) }
                    .onFailure { images.delete(listOf(warped.data)) }
            }
        }
    }

    private suspend fun update(page: Page, change: (Page) -> Page) = documents.updatePage(page.id, change)

    private fun Page.straightened(transform: PageTransform): Page =
        clock.now().let { now -> withFineRotation(transform.fineRotation, now).withKeystone(transform.keystone, now) }
}
