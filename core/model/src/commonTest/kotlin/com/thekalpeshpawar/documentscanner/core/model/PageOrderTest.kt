package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.document.PageOrder
import com.thekalpeshpawar.documentscanner.core.model.document.PageOrderError
import com.thekalpeshpawar.documentscanner.core.model.document.PageRemoval
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlin.test.Test

class PageOrderTest {

    private fun page(id: String, index: Int) =
        Page.captured(PageId(id), DocumentId("d"), index, ImageRef("$id.jpg"), CropQuad.FULL, T0)

    private val pages = listOf(page("a", 0), page("b", 1), page("c", 2))

    private fun List<Page>.ids() = sortedBy { it.index }.map { it.id.value }

    @Test
    fun `moving the first page to the end re-indexes every page`() {
        val moved = PageOrder.move(pages, 0, 2).successValue()
        assertThat(moved.ids()).containsExactly("b", "c", "a")
        assertThat(PageOrder.isContiguous(moved)).isTrue()
    }

    @Test
    fun `moving a page onto its own position changes nothing`() {
        assertThat(PageOrder.move(pages, 1, 1).successValue()).isEqualTo(pages)
    }

    @Test
    fun `moves outside the document are rejected`() {
        listOf(-1 to 0, 0 to 3, 3 to 0).forEach { (from, to) ->
            assertThat(PageOrder.move(pages, from, to).errorValue(), name = "$from->$to").isEqualTo(PageOrderError.INDEX_OUT_OF_RANGE)
        }
    }

    @Test
    fun `removing a middle page closes the gap`() {
        val removal = PageOrder.remove(pages, PageId("b")).successValue() as PageRemoval.PagesRemain
        assertThat(removal.pages.ids()).containsExactly("a", "c")
        assertThat(PageOrder.isContiguous(removal.pages)).isTrue()
    }

    @Test
    fun `removing the only page empties the document`() {
        assertThat(PageOrder.remove(listOf(page("a", 0)), PageId("a")).successValue()).isEqualTo(PageRemoval.DocumentEmptied)
    }

    @Test
    fun `removing a page that is not in the document is rejected`() {
        assertThat(PageOrder.remove(pages, PageId("z")).errorValue()).isEqualTo(PageOrderError.PAGE_NOT_FOUND)
    }

    @Test
    fun `gaps and duplicates are not contiguous, and re-indexing repairs gaps in order`() {
        assertThat(PageOrder.isContiguous(listOf(page("a", 0), page("b", 2)))).isFalse()
        assertThat(PageOrder.isContiguous(listOf(page("a", 0), page("b", 0)))).isFalse()
        assertThat(PageOrder.isContiguous(emptyList())).isTrue()
        val repaired = PageOrder.reindexed(listOf(page("c", 7), page("a", 2)))
        assertThat(repaired.map { it.id.value to it.index }).containsExactly("a" to 0, "c" to 1)
    }

}
