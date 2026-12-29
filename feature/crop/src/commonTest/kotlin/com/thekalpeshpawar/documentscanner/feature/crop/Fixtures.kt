package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred

/** A quad from the coordinates of its four corners, clockwise from the top left. */
fun quadOf(vararg values: Float): CropQuad =
    CropQuad.ordered(values.toList().chunked(2) { (x, y) -> NormalizedPoint(x, y) }).getOrNull()!!

/** The corners stored in [croppedPage]. */
val storedQuad = quadOf(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)

/** A page that was never confirmed. */
fun newPage(transform: PageTransform = PageTransform()): Page = Page.captured(
    PageId("page"), DocumentId("document"), 0, ImageRef("pages/page/original.jpg"), storedQuad, Instant.fromEpochSeconds(0),
).copy(transform = transform)

/** A page with a confirmed crop. */
fun croppedPage(transform: PageTransform = PageTransform()): Page = newPage(transform).copy(warped = ImageRef("pages/page/warped.jpg"))

/** Every combination of quarter turns and flips. */
fun turnsAndFlips(): List<PageTransform> = Rotation.entries.flatMap { rotation ->
    listOf(false, true).flatMap { horizontal ->
        listOf(false, true).map { PageTransform(rotation = rotation, flipHorizontal = horizontal, flipVertical = it) }
    }
}

/** An image without pixels. */
class EmptyImage(override val width: Int = 3, override val height: Int = 4) : ImageBitmap {
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha = false
    override val config = ImageBitmapConfig.Argb8888

    override fun readPixels(buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int) = Unit

    override fun prepareToDraw() = Unit
}

/** Serves [page] and remembers what is saved. */
class FakeCropPages(var page: Page?) : CropPages {
    var size = PixelSize(3000, 4000)
    var photoError: DataError.Local? = null
    var detected: Result<CropQuad, DataError.Local> = Result.Success(CropQuad.FULL)
    var detectGate = CompletableDeferred(Unit)
    var saveError: DataError.Local? = null
    var saveGate = CompletableDeferred(Unit)

    /** Longest edges of the requested photos. */
    val loadedEdges = mutableListOf<Int>()

    /** The saved corners and transforms. */
    val saved = mutableListOf<Pair<CropQuad, PageTransform>>()

    override suspend fun page(id: PageId) = page?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun photoSize(page: Page) = Result.Success(size)

    override suspend fun photo(page: Page, maxEdge: Int): Result<ImageBitmap, DataError.Local> {
        photoError?.let { return Result.Error(it) }
        loadedEdges += maxEdge
        return Result.Success(EmptyImage())
    }

    override suspend fun detect(page: Page): Result<CropQuad, DataError.Local> {
        detectGate.await()
        return detected
    }

    override suspend fun save(page: Page, quad: CropQuad, transform: PageTransform): EmptyResult<DataError.Local> {
        saveGate.await()
        saveError?.let { return Result.Error(it) }
        saved += quad to transform
        return Result.Success(Unit)
    }
}
