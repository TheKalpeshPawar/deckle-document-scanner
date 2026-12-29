package com.thekalpeshpawar.documentscanner.core.image.storage

import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class SmallCopyIntegrationTest {
    private val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "small-copies-${Uuid.random()}"
    private val store = FilePageImageStore(root, DefaultDispatcherProvider())

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(root)

    @Test
    fun fineLinesBecomeEvenGrey() = runTest {
        listOf(400 to 1, 260 to 1, 101 to 4).forEach { (maxEdge, lineWidth) ->
            val copy = smallCopy(imageOf(1000, 800) { x, _ -> if (x / lineWidth % 2 == 0) WHITE else BLACK }, maxEdge)
            for (y in 0 until copy.height) for (x in 0 until copy.width) {
                assertThat(copy.colorAt(x, y) and 0xFF, "$maxEdge at $x, $y").isBetween(96, 160)
            }
        }
    }

    @Test
    fun edgeStaysInPlace() = runTest {
        val halves = imageOf(1600, 1200) { x, y -> if (x < 800 && y < 600) BLACK else WHITE }
        val copy = smallCopy(halves, 100)
        assertThat(copy.width to copy.height).isEqualTo(100 to 75)
        assertThat(copy.colorAt(49, 36)).isEqualTo(BLACK)
        assertThat(copy.colorAt(50, 36)).isEqualTo(WHITE)
        assertThat(copy.colorAt(49, 38)).isEqualTo(WHITE)
    }

    @Test
    fun veryNarrowImageIsShrunk() = runTest {
        val copy = smallCopy(imageOf(2000, 1) { _, _ -> WHITE }, 50)
        assertThat(copy.width to copy.height).isEqualTo(50 to 1)
        assertThat(copy.colorAt(25, 0)).isEqualTo(WHITE)
    }

    private suspend fun smallCopy(image: DecodedImage, maxEdge: Int): DecodedImage {
        val png = ByteArrayOutputStream().also { ImageIO.write(image.image, "png", it) }.toByteArray()
        val saved = store.saveOriginal(PageId("page-${Uuid.random()}"), png).getOrNull()!!
        return store.load(saved, maxEdge).getOrNull()!!
    }

    private companion object {
        const val BLACK = 0x000000
        const val WHITE = 0xFFFFFF
    }
}
