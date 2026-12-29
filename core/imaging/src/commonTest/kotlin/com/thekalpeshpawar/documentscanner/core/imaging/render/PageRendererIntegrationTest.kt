package com.thekalpeshpawar.documentscanner.core.imaging.render

import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.TestScene
import com.thekalpeshpawar.documentscanner.core.imaging.colorAt
import com.thekalpeshpawar.documentscanner.core.imaging.loadOpenCv
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.FileSystem
import okio.SYSTEM

class PageRendererIntegrationTest {
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "render-${Uuid.random()}"
    private val store = FilePageImageStore(root, DefaultDispatcherProvider())
    private val renderer = OpenCvPageRenderer(store, { image, _ -> image }, DefaultDispatcherProvider())
    private val scheduler = CountingScheduler()
    private val tilted = quadOf(0.3f, 0.12f, 0.8f, 0.25f, 0.68f, 0.9f, 0.18f, 0.75f)

    init {
        loadOpenCv()
        FileSystem.SYSTEM.createDirectories(root)
    }

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(root)

    @Test
    fun quarterTurnsAndFlipsMoveEveryPixelExactly() = runTest {
        val width = 37
        val height = 23
        fun color(x: Int, y: Int) = (x * 6 shl 16) or (y * 10 shl 8) or ((x * y) % 256)
        val image = save(bmpOf(width, height, ::color))
        allTransforms().filter { it.keystone.isNone && it.fineRotation.isNone }.forEach { transform ->
            val drawn = render(pageOf(image, transform = transform))
            for (y in 0 until drawn.height) for (x in 0 until drawn.width) {
                val turnedX = if (transform.flipHorizontal) drawn.width - 1 - x else x
                val turnedY = if (transform.flipVertical) drawn.height - 1 - y else y
                val (sourceX, sourceY) = when (transform.rotation) {
                    Rotation.NONE -> turnedX to turnedY
                    Rotation.CLOCKWISE_90 -> turnedY to height - 1 - turnedX
                    Rotation.HALF_TURN -> width - 1 - turnedX to height - 1 - turnedY
                    Rotation.CLOCKWISE_270 -> width - 1 - turnedY to turnedX
                }
                assertThat(drawn.colorAt(x, y), "$transform at $x, $y").isEqualTo(color(sourceX, sourceY))
            }
        }
    }

    @Test
    fun everyCombinationDrawsTheContentWhereTheLayoutPutsIt() = runTest {
        val size = PixelSize(320, 240)
        val image = save(bmpOf(size.width, size.height) { x, y -> positionColor(x.toDouble() / 319, y.toDouble() / 239) })
        listOf(quadOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), tilted).forEach { quad ->
            allTransforms().forEach { transform ->
                val drawn = render(pageOf(image, quad, transform))
                val layout = pageLayout(size, quad, transform)
                assertThat(PixelSize(drawn.width, drawn.height)).isEqualTo(layout.size)
                val toImage = layout.pixelTransform(size, layout.size).inverse()
                listOf(0.1, 0.5, 0.9).forEach { across ->
                    listOf(0.1, 0.5, 0.9).forEach { down ->
                        val x = (across * (drawn.width - 1)).roundToInt()
                        val y = (down * (drawn.height - 1)).roundToInt()
                        val (sourceX, sourceY) = toImage.map(x.toDouble(), y.toDouble())
                        val expected = positionColor(sourceX / 319, sourceY / 239)
                        assertThat(difference(drawn.colorAt(x, y), expected), "$quad $transform at $x, $y").isLessThan(4)
                    }
                }
            }
        }
    }

    @Test
    fun photographedPageFillsTheResult() = runTest {
        val scene = TestScene(tilted.corners, noise = 0)
        val page = pageOf(store.saveWarped(PageId("photo"), scene.draw()).getOrNull()!!, tilted)
        val drawn = render(page)
        val middleX = drawn.width / 2
        val middleY = drawn.height / 2
        listOf(3 to 3, middleX to 3, drawn.width - 4 to 3, 3 to middleY, drawn.width - 4 to middleY, 3 to drawn.height - 4, drawn.width - 4 to drawn.height - 4)
            .forEach { (x, y) -> assertThat(drawn.colorAt(x, y) and 0xFF, "paper at $x, $y").isBetween(205, 245) }
    }

    @Test
    fun deskewedImageIsUsedInsteadOfTheOriginal() = runTest {
        val original = save(bmpOf(40, 40) { _, _ -> 0xFF0000 })
        val warped = store.saveOriginal(PageId("warped"), Buffer().write(bmpOf(20, 30) { _, _ -> 0x0000FF })).getOrNull()!!
        val drawn = render(pageOf(original, tilted).copy(warped = warped))
        assertThat(PixelSize(drawn.width, drawn.height)).isEqualTo(PixelSize(20, 30))
        assertThat(drawn.colorAt(10, 10)).isEqualTo(0x0000FF)
    }

    @Test
    fun previewShowsTheSamePlacesAsTheFullPage() = runTest {
        val image = save(bmpOf(800, 600) { x, y -> positionColor(x / 799.0, y / 599.0) })
        val transform = allTransforms().last()
        val full = render(pageOf(image, tilted, transform))
        val preview = render(pageOf(image, tilted, transform), maxEdge = 100)
        assertThat(maxOf(preview.width, preview.height)).isEqualTo(100)
        listOf(0.1, 0.5, 0.9).forEach { share ->
            val small = preview.colorAt((share * preview.width).toInt(), (share * preview.height).toInt())
            val large = full.colorAt((share * full.width).toInt(), (share * full.height).toInt())
            assertThat(difference(small, large), "difference at $share").isLessThan(6)
        }
    }

    @Test
    fun thinLinesSurviveTheWarp() = runTest {
        val image = save(bmpOf(600, 400) { x, _ -> if (x % 8 < 2) 0 else 0xFFFFFF })
        val drawn = render(pageOf(image, transform = PageTransform(fineRotation = fine(3f))))
        val row = (0 until drawn.width).map { drawn.colorAt(it, drawn.height / 2) and 0xFF }
        row.windowed(10).forEach { part ->
            assertThat(part.min(), "darkest of $part").isLessThan(70)
            assertThat(part.max(), "lightest of $part").isGreaterThan(200)
        }
    }

    @Test
    fun hugePageIsLimited() = runTest {
        val image = save(bmpOf(9000, 90) { _, _ -> 0x808080 })
        assertThat(renderer.size(pageOf(image)).getOrNull()).isEqualTo(PixelSize(8000, 80))
        assertThat(render(pageOf(image)).width).isEqualTo(8000)
    }

    @Test
    fun singlePixelPageIsDrawn() = runTest {
        val image = save(bmpOf(1, 1) { _, _ -> 0x123456 })
        assertThat(render(pageOf(image, transform = allTransforms().last()), maxEdge = 1).colorAt(0, 0)).isEqualTo(0x123456)
    }

    @Test
    fun filterReceivesTheFinishedGeometry() = runTest {
        val image = save(bmpOf(40, 20) { _, _ -> 0 })
        val received = mutableListOf<Pair<PixelSize, PageFilter>>()
        val filtering = OpenCvPageRenderer(
            store,
            { input, filter -> input.also { received += PixelSize(it.width, it.height) to filter } },
            DefaultDispatcherProvider(),
        )
        filtering.render(pageOf(image, transform = PageTransform(rotation = Rotation.CLOCKWISE_90, filter = PageFilter.SHARPEN)))
        assertThat(received).isEqualTo(listOf(PixelSize(20, 40) to PageFilter.SHARPEN))
    }

    @Test
    fun missingImageIsAnError() = runTest {
        val page = pageOf(ImageRef("pages/none/original.jpg"))
        assertThat(renderer.render(page)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(cropper().crop(page, tilted)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(scheduler.started).isEqualTo(emptyList<WorkKind>())
    }

    @Test
    fun cropSavesOnlyTheDeskewedOriginal() = runTest {
        val image = save(bmpOf(80, 60) { _, _ -> 0x808080 })
        val page = pageOf(image, transform = PageTransform(rotation = Rotation.CLOCKWISE_90)).copy(warped = ImageRef("pages/old/warped.jpg"))
        val saved = cropper().crop(page, tilted).getOrNull()
        assertThat(saved).isNotNull()
        assertThat(store.size(saved!!).getOrNull()).isEqualTo(tilted.outputSize(80, 60))
        assertThat(store.size(image).getOrNull()).isEqualTo(PixelSize(80, 60))
        assertThat(scheduler.started).isEqualTo(listOf(WorkKind.WARP))
    }

    @Test
    fun cancelledCropLeavesNoFile() = runTest {
        val image = save(bmpOf(80, 60) { _, _ -> 0x808080 })
        scheduler.afterWork = { throw CancellationException("stopped") }
        assertFailsWith<CancellationException> { cropper().crop(pageOf(image), tilted) }
        assertThat(FileSystem.SYSTEM.listRecursively(root).filter { it.name.endsWith("jpg") }.firstOrNull()).isNull()
        assertThat(store.size(image) is Result.Success).isTrue()
    }

    private fun cropper() = PageCropper(renderer, store, scheduler)

    private suspend fun save(bmp: ByteArray): ImageRef = store.saveOriginal(PageId("page"), Buffer().write(bmp)).getOrNull()!!

    private suspend fun render(page: Page, maxEdge: Int? = null): DecodedImage = renderer.render(page, maxEdge).getOrNull()!!

    /** A colour that tells the position: red grows to the right, green grows downwards. */
    private fun positionColor(across: Double, down: Double): Int =
        ((across * 200).roundToInt().coerceIn(0, 255) shl 16) or ((down * 200).roundToInt().coerceIn(0, 255) shl 8) or 0x40

    /** Largest difference between the colour channels of [a] and [b]. */
    private fun difference(a: Int, b: Int): Int = listOf(16, 8, 0).maxOf { abs((a shr it and 0xFF) - (b shr it and 0xFF)) }
}
