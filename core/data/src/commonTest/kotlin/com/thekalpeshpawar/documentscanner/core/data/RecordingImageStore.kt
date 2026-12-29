package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import okio.Source

/** Image store without files that records deletions. */
class RecordingImageStore : PageImageStore {
    /** Every image that was asked to be deleted. */
    val deleted = mutableListOf<ImageRef>()

    /** Result of the next deletions. */
    var deleteResult: EmptyResult<DataError.Local> = Result.Success(Unit)

    override suspend fun saveOriginal(page: PageId, content: Source) = error("not used")

    override suspend fun saveWarped(page: PageId, image: DecodedImage) = error("not used")

    override suspend fun size(image: ImageRef) = error("not used")

    override suspend fun load(image: ImageRef, maxEdge: Int?) = error("not used")

    override suspend fun plainJpeg(image: ImageRef) = error("not used")

    override suspend fun delete(images: List<ImageRef>): EmptyResult<DataError.Local> {
        deleted += images
        return deleteResult
    }
}
