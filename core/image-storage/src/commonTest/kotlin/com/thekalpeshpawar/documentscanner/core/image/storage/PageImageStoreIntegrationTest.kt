package com.thekalpeshpawar.documentscanner.core.image.storage

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEqualTo
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.FileSystem
import okio.ForwardingSource
import okio.IOException
import okio.Path.Companion.toPath
import okio.SYSTEM

class PageImageStoreIntegrationTest {
    private val files = FileSystem.SYSTEM
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "images-${Uuid.random()}"
    private val store = FilePageImageStore(root, DefaultDispatcherProvider())
    private val page = PageId("3f2c")

    /** 60 by 40 pixels: red top left, green top right, blue bottom left, white bottom right. */
    private val corners = imageOf(60, 40) { x, y ->
        if (y < 20) (if (x < 30) RED else GREEN) else (if (x < 30) BLUE else WHITE)
    }
    private val photo = encodeJpeg(corners, 100)

    @AfterTest
    fun deleteFiles() = files.deleteRecursively(root)

    @Test
    fun originalKeepsItsBytes() = runTest {
        val saved = store.saveOriginal(page, photo).getOrNull()
        assertThat(saved).isEqualTo(ImageRef("pages/3f2c/original.jpg"))
        assertThat(files.read(root / "pages/3f2c/original.jpg".toPath()) { readByteArray() }.contentEquals(photo)).isTrue()
    }

    @Test
    fun existingOriginalIsNotReplaced() = runTest {
        store.saveOriginal(page, photo)
        assertThat(store.saveOriginal(page, transparentPng)).isEqualTo(Result.Error(DataError.Local.UNKNOWN))
        assertThat(fileNames()).containsExactly("original.jpg")
    }

    @Test
    fun everyOrientationIsReadUpright() = runTest {
        val expected = mapOf(
            1 to listOf(RED, GREEN, BLUE, WHITE),
            2 to listOf(GREEN, RED, WHITE, BLUE),
            3 to listOf(WHITE, BLUE, GREEN, RED),
            4 to listOf(BLUE, WHITE, RED, GREEN),
            5 to listOf(RED, BLUE, GREEN, WHITE),
            6 to listOf(BLUE, RED, WHITE, GREEN),
            7 to listOf(WHITE, GREEN, BLUE, RED),
            8 to listOf(GREEN, WHITE, RED, BLUE),
        )
        expected.forEach { (orientation, colors) ->
            val id = PageId("page-$orientation")
            val saved = store.saveOriginal(id, photo.withExifOrientation(orientation)).getOrNull()!!
            val image = store.load(saved).getOrNull()!!
            val size = if (orientation < 5) 60 to 40 else 40 to 60
            assertThat(image.width to image.height, "size $orientation").isEqualTo(size)
            assertThat(store.size(saved).getOrNull(), "size without decoding $orientation").isEqualTo(PixelSize(size.first, size.second))
            assertThat(image.cornerColors(), "corners $orientation").isEqualTo(colors)
        }
    }

    @Test
    fun plainJpegKeepsThePixelsAndDropsEverythingElse() = runTest {
        val photo = corners.toPageJpeg(100).bytes
        val comment = byteArrayOf(-1, 0xFE.toByte(), 0, 5) + "GPS".encodeToByteArray()
        val withComment = photo.copyOfRange(0, 2) + comment + photo.copyOfRange(2, photo.size)
        val saved = store.saveOriginal(page, withComment.withExifOrientation(1) + "GPS behind the image".encodeToByteArray()).getOrNull()!!
        val plain = store.plainJpeg(saved).getOrNull()!!
        assertThat(Triple(plain.width, plain.height, plain.isGray)).isEqualTo(Triple(60, 40, false))
        listOf("Exif", "GPS").forEach { assertThat(plain.bytes.decodeToString().contains(it), it).isEqualTo(false) }
        val again = store.saveOriginal(PageId("again"), plain.bytes).getOrNull()!!
        val (first, second) = listOf(saved, again).map { store.load(it).getOrNull()!! }
        for (y in 0 until 40) for (x in 0 until 60) assertThat(second.colorAt(x, y)).isEqualTo(first.colorAt(x, y))
        assertThat(store.plainJpeg(again).getOrNull()!!.bytes.contentEquals(plain.bytes)).isTrue()
    }

    @Test
    fun plainJpegIsNotOfferedWhenItWouldLookDifferent() = runTest {
        val photo = corners.toPageJpeg(100).bytes
        val profile = byteArrayOf(-1, 0xE2.toByte(), 0, 5, 1, 2, 3)
        val refused = mapOf(
            "turned" to photo.withExifOrientation(6),
            "colour profile" to photo.copyOfRange(0, 2) + profile + photo.copyOfRange(2, photo.size),
            "png" to transparentPng,
        )
        refused.forEach { (name, bytes) ->
            assertThat(store.plainJpeg(store.saveOriginal(PageId(name), bytes).getOrNull()!!), name).isEqualTo(Result.Success(null))
        }
        assertThat(store.plainJpeg(ImageRef("pages/none.jpg"))).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        photo.indices.step(7).forEach { assertThat(plainJpegOf(photo.copyOf(it)), "cut at $it").isEqualTo(null) }
    }

    @Test
    fun smallCopyKeepsShapeAndOrientation() = runTest {
        val large = encodeJpeg(imageOf(1200, 800) { x, y -> if (y < 400) (if (x < 600) RED else GREEN) else (if (x < 600) BLUE else WHITE) }, 95)
        val saved = store.saveOriginal(page, large.withExifOrientation(6)).getOrNull()!!
        val image = store.load(saved, maxEdge = 90).getOrNull()!!
        assertThat(image.height).isEqualTo(90)
        assertThat(image.width).isBetween(59, 61)
        assertThat(image.cornerColors()).containsExactly(BLUE, RED, WHITE, GREEN)
    }

    @Test
    fun smallImageIsNotEnlarged() = runTest {
        val saved = store.saveOriginal(page, photo).getOrNull()!!
        val image = store.load(saved, maxEdge = 500).getOrNull()!!
        assertThat(image.width to image.height).isEqualTo(60 to 40)
    }

    @Test
    fun transparentAreasBecomeWhite() = runTest {
        val saved = store.saveOriginal(page, transparentPng).getOrNull()!!
        assertThat(saved.path).isEqualTo("pages/3f2c/original.png")
        assertThat(store.load(saved).getOrNull()!!.colorAt(0, 0)).isEqualTo(WHITE)
    }

    @Test
    fun webpIsReadInFullSizeAndAsSmallCopy() = runTest {
        val saved = store.saveOriginal(page, cornersWebp).getOrNull()!!
        assertThat(saved.path).isEqualTo("pages/3f2c/original.webp")
        assertThat(store.load(saved).getOrNull()!!.cornerColors()).containsExactly(RED, GREEN, BLUE, WHITE)
        val copy = store.load(saved, maxEdge = 30).getOrNull()!!
        assertThat(copy.width to copy.height).isEqualTo(30 to 20)
        assertThat(copy.cornerColors()).containsExactly(RED, GREEN, BLUE, WHITE)
    }

    @Test
    fun bmpIsRead() = runTest {
        val saved = store.saveOriginal(page, cornersBmp).getOrNull()!!
        assertThat(saved.path).isEqualTo("pages/3f2c/original.bmp")
        val image = store.load(saved).getOrNull()!!
        assertThat(listOf(image.colorAt(0, 0), image.colorAt(1, 0), image.colorAt(0, 1), image.colorAt(1, 1)))
            .containsExactly(RED, GREEN, BLUE, WHITE)
    }

    @Test
    fun newWarpedImageKeepsTheEarlierOne() = runTest {
        val first = store.saveWarped(page, corners).getOrNull()!!
        val second = store.saveWarped(page, corners).getOrNull()!!
        assertThat(second).isNotEqualTo(first)
        assertThat(store.load(first).getOrNull()!!.cornerColors()).containsExactly(RED, GREEN, BLUE, WHITE)
        store.delete(listOf(first))
        assertThat(store.load(first)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(store.size(first)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(store.load(second).getOrNull()!!.width).isEqualTo(60)
    }

    @Test
    fun deletingEveryImageRemovesTheFolder() = runTest {
        val images = listOf(store.saveOriginal(page, photo), store.saveWarped(page, corners)).map { it.getOrNull()!! }
        assertThat(store.delete(images)).isEqualTo(Result.Success(Unit))
        assertThat(files.exists(root / "pages/3f2c".toPath())).isFalse()
        assertThat(store.delete(images)).isEqualTo(Result.Success(Unit))
    }

    @Test
    fun unreadableFileIsRefusedWithoutLeftovers() = runTest {
        listOf(byteArrayOf(), "not an image".encodeToByteArray(), "BM but no image".encodeToByteArray(), gif, heicStart).forEach {
            assertThat(store.saveOriginal(page, it)).isEqualTo(Result.Error(DataError.Local.UNSUPPORTED_FORMAT))
        }
        assertThat(files.exists(root / "pages/3f2c".toPath())).isFalse()
    }

    @Test
    fun interruptedContentIsRefusedWithoutLeftovers() = runTest {
        val interrupted = object : ForwardingSource(Buffer().write(photo.copyOf(200))) {
            override fun read(sink: Buffer, byteCount: Long): Long =
                super.read(sink, byteCount).also { if (it < 0) throw IOException("No space or connection") }
        }
        assertThat(store.saveOriginal(page, interrupted)).isEqualTo(Result.Error(DataError.Local.UNSUPPORTED_FORMAT))
        assertThat(files.exists(root / "pages/3f2c".toPath())).isFalse()
    }

    private fun fileNames() = files.listOrNull(root / "pages/3f2c".toPath()).orEmpty().map { it.name }

    /** Pure colours nearest to the top left, top right, bottom left and bottom right corner. */
    private fun DecodedImage.cornerColors(): List<Int> =
        listOf(5 to 5, width - 6 to 5, 5 to height - 6, width - 6 to height - 6).map { (x, y) ->
            val color = colorAt(x, y)
            listOf(16, 8, 0).fold(0) { pure, shift -> if ((color shr shift) and 0xFF > 127) pure or (0xFF shl shift) else pure }
        }

    private companion object {
        const val RED = 0xFF0000
        const val GREEN = 0x00FF00
        const val BLUE = 0x0000FF
        const val WHITE = 0xFFFFFF
    }
}
