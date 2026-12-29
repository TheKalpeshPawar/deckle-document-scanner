package com.thekalpeshpawar.documentscanner.core.imaging.render

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isSameInstanceAs
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.imageOf
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class PagePreviewsIntegrationTest {
    /** Draws squares of 10 by 10 pixels, which take 400 bytes. */
    private class FakeRenderer : PageRenderer {
        val drawn = mutableListOf<Page>()
        var error: DataError.Local? = null

        override suspend fun size(page: Page) = Result.Success(PixelSize(10, 10))

        override suspend fun load(page: Page, maxEdge: Int?) = Result.Success(ImageLoad(10, 10))

        override suspend fun render(page: Page, maxEdge: Int?): Result<DecodedImage, DataError.Local> {
            error?.let { return Result.Error(it) }
            drawn += page
            return Result.Success(imageOf(10, 10) { _, _ -> 0 })
        }
    }

    private val renderer = FakeRenderer()
    private val filtered = mutableListOf<PageFilter>()
    private val filters = ImageFilters { _, filter ->
        filtered += filter
        imageOf(10, 10) { _, _ -> 0xFFFFFF }
    }
    private val first = pageOf(ImageRef("pages/1/original.jpg"))
    private val second = pageOf(ImageRef("pages/2/original.jpg"))
    private val third = pageOf(ImageRef("pages/3/original.jpg"))

    private fun previews(capacity: Long = 10_000) = PagePreviews(renderer, filters, CountingScheduler(), capacity)

    @Test
    fun samePreviewIsDrawnOnce() = runTest {
        val previews = previews()
        val drawn = previews.load(first, 100).getOrNull()!!
        val renumbered = first.copy(index = 5, updatedAt = Instant.fromEpochSeconds(9))
        assertThat(previews.load(renumbered, 100).getOrNull()!!).isSameInstanceAs(drawn)
        assertThat(renderer.drawn.size).isEqualTo(1)
    }

    @Test
    fun everyVisibleChangeIsDrawnAgain() = runTest {
        val previews = previews()
        val variants = listOf(
            first,
            first.copy(cropQuad = quadOf(0.1f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)),
            first.copy(warped = ImageRef("pages/1/warped-a.jpg")),
            first.copy(warped = ImageRef("pages/1/warped-b.jpg")),
            first.copy(transform = PageTransform(rotation = Rotation.HALF_TURN)),
            first.copy(transform = PageTransform(flipHorizontal = true)),
            first.copy(transform = PageTransform(flipVertical = true)),
            first.copy(transform = PageTransform(fineRotation = fine(1f))),
        )
        variants.forEach { previews.load(it, 100) }
        previews.load(first, 50)
        assertThat(renderer.drawn.size).isEqualTo(variants.size + 1)
    }

    @Test
    fun longestUnusedPreviewIsRemovedFirst() = runTest {
        val previews = previews(capacity = 800)
        listOf(first, second, first, third, first, second).forEach { previews.load(it, 100) }
        assertThat(renderer.drawn).containsExactly(first, second, third, second)
    }

    @Test
    fun switchingFiltersDrawsThePageOnce() = runTest {
        val previews = previews()
        val pages = PageFilter.entries.map { first.copy(transform = PageTransform(filter = it)) }
        (pages + pages).forEach { previews.load(it, 100) }
        assertThat(renderer.drawn).containsExactly(first)
        assertThat(filtered).isEqualTo(PageFilter.entries - PageFilter.ORIGINAL)
    }

    @Test
    fun previewLargerThanTheCacheIsStillReturned() = runTest {
        val previews = previews(capacity = 399)
        repeat(2) { assertThat(previews.load(first, 100).getOrNull()?.width).isEqualTo(10) }
        assertThat(renderer.drawn.size).isEqualTo(2)
    }

    @Test
    fun errorIsNotKept() = runTest {
        val previews = previews()
        renderer.error = DataError.Local.NOT_FOUND
        val filteredPage = first.copy(transform = PageTransform(filter = PageFilter.SHARPEN))
        assertThat(previews.load(filteredPage, 100)).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        renderer.error = null
        assertThat(previews.load(filteredPage, 100).getOrNull()?.width).isEqualTo(10)
    }

    @Test
    fun cacheTakesAnEighthOfTheMemoryUpToItsLimit() {
        val megabyte = 1024L * 1024
        assertThat(previewCacheBytes(256 * megabyte)).isEqualTo(32 * megabyte)
        assertThat(previewCacheBytes(Long.MAX_VALUE)).isEqualTo(128 * megabyte)
    }
}
