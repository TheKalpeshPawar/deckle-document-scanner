package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import okio.Source

/** The image files of pages in app-private storage. */
interface PageImageStore {
    /**
     * Copies the unchanged [content] of a photo to the original of [page] and closes it; an existing original is never replaced.
     * Content that cannot be read or has none of the formats of [ImageFormat] is an unsupported format.
     */
    suspend fun saveOriginal(page: PageId, content: Source): Result<ImageRef, DataError.Local>

    /** Saves [image] as a new de-skewed image of [page], next to any earlier one. */
    suspend fun saveWarped(page: PageId, image: DecodedImage): Result<ImageRef, DataError.Local>

    /** Full size of an upright image, read without decoding its pixels. */
    suspend fun size(image: ImageRef): Result<PixelSize, DataError.Local>

    /** Reads an image upright, scaled down so that its longer edge is at most [maxEdge] pixels, or in full size when null. */
    suspend fun load(image: ImageRef, maxEdge: Int? = null): Result<DecodedImage, DataError.Local>

    /**
     * The stored JPEG file of [image] without its metadata and with unchanged pixels. It is null for other formats, and
     * for photos that only look right with their metadata, because they are turned or have a colour profile.
     */
    suspend fun plainJpeg(image: ImageRef): Result<PageJpeg?, DataError.Local>

    /** Deletes the files of [images]; files that are already gone are skipped. */
    suspend fun delete(images: List<ImageRef>): EmptyResult<DataError.Local>
}
