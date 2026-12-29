package com.thekalpeshpawar.documentscanner.feature.crop

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageCropper
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import java.awt.image.BufferedImage
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okio.FileSystem

/** Saves crops with real image files; drawing and the database are replaced. */
class StoredCropPagesIntegrationTest {
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "crop-${Uuid.random()}"
    private val store = FilePageImageStore(root, DefaultDispatcherProvider())
    private val renderer = PlainRenderer()
    private val documents = OnePage(croppedPage(PageTransform(rotation = Rotation.CLOCKWISE_90, filter = PageFilter.SHARPEN)))
    private val pages = StoredCropPages(
        documents, store, PagePreviews(renderer, { image, _ -> image }, DirectScheduler, 1_000_000), NoPageDetector,
        PageCropper(renderer, store, DirectScheduler), DirectScheduler, Clock.System,
    )
    private val straightening = Straightening(3f, 4, 5)

    init {
        FileSystem.SYSTEM.createDirectories(root)
    }

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(root)

    private fun savedImages() = FileSystem.SYSTEM.listRecursively(root).filter { FileSystem.SYSTEM.metadata(it).isRegularFile }.toList()

    @Test
    fun movedCornersSaveANewImageAndKeepTheOtherEdits() = runTest {
        val page = documents.stored
        assertThat(pages.save(page, CropQuad.FULL, straightening.applyTo(page.transform))).isEqualTo(Result.Success(Unit))
        assertThat(documents.stored.cropQuad).isEqualTo(CropQuad.FULL)
        assertThat(documents.stored.transform).isEqualTo(straightening.applyTo(page.transform))
        assertThat(store.size(documents.stored.warped!!).getOrNull()).isNotNull()
        assertThat(documents.stored.warped != page.warped).isTrue()
    }

    @Test
    fun straighteningAloneKeepsTheCroppedImage() = runTest {
        val page = documents.stored
        pages.save(page, page.cropQuad, straightening.applyTo(page.transform))
        assertThat(documents.stored.warped).isEqualTo(page.warped)
        assertThat(Straightening.of(documents.stored.transform)).isEqualTo(straightening)
        assertThat(savedImages().size).isEqualTo(0)
    }

    @Test
    fun unconfirmedPageGetsAnImageForItsUnchangedCorners() = runTest {
        documents.stored = newPage()
        pages.save(documents.stored, documents.stored.cropQuad, PageTransform())
        assertThat(documents.stored.isCropped).isTrue()
    }

    @Test
    fun failedSaveLeavesNoImage() = runTest {
        documents.error = DataError.Local.DISK_FULL
        assertThat(pages.save(documents.stored, CropQuad.FULL, PageTransform())).isEqualTo(Result.Error(DataError.Local.DISK_FULL))
        assertThat(savedImages().size).isEqualTo(0)
    }

    @Test
    fun photoIsShownWithoutTheEditsOfThePage() = runTest {
        assertThat(pages.photo(documents.stored, 100).getOrNull()).isNotNull()
        val drawn = renderer.drawn.single()
        assertThat(Triple(drawn.cropQuad, drawn.warped, drawn.transform)).isEqualTo(Triple(CropQuad.FULL, null as ImageRef?, PageTransform()))
    }
}

/** Draws every page as a small black image. */
private class PlainRenderer : PageRenderer {
    val drawn = mutableListOf<Page>()

    override suspend fun size(page: Page) = Result.Success(PixelSize(30, 40))

    override suspend fun load(page: Page, maxEdge: Int?) = Result.Success(ImageLoad(30, 40))

    override suspend fun render(page: Page, maxEdge: Int?): Result<DecodedImage, DataError.Local> {
        drawn += page
        return Result.Success(DecodedImage(BufferedImage(30, 40, BufferedImage.TYPE_INT_RGB)))
    }
}

private object DirectScheduler : PageScheduler {
    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E> = work()
}

private object NoPageDetector : QuadDetector {
    override suspend fun detect(image: ImageRef) = Result.Success(CropQuad.FULL)
}

/** A repository that holds only [stored]; changing it fails with [error] when that is set. */
private class OnePage(var stored: Page, var error: DataError.Local? = null) : DocumentRepository by unusedRepository() {
    override suspend fun page(id: PageId) = Result.Success(stored)

    override suspend fun updatePage(id: PageId, change: (Page) -> Page): EmptyResult<DataError.Local> {
        error?.let { return Result.Error(it) }
        stored = change(stored)
        return Result.Success(Unit)
    }
}

private fun unusedRepository(): DocumentRepository = java.lang.reflect.Proxy.newProxyInstance(
    DocumentRepository::class.java.classLoader,
    arrayOf(DocumentRepository::class.java),
) { _, method, _ -> error("${method.name} is not used") } as DocumentRepository
