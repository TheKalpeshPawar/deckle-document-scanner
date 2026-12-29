package com.thekalpeshpawar.documentscanner.core.model.document

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.time.Instant

/** A document on this device: its name and sync state; its pages are held separately. */
data class Document(
    val id: DocumentId,
    val name: DocumentName,
    val createdAt: Instant,
    val updatedAt: Instant,
    val sync: SyncState,
    val draft: DraftState = DraftState.NONE,
) {
    /** True while the user has not finished the document on this device. */
    val isDraft: Boolean get() = draft != DraftState.NONE
}

/** Whether a document is unfinished, and what is left when its draft is discarded. */
enum class DraftState {
    /** The document is finished. */
    NONE,

    /** The document has never been finished; discarding the draft deletes it. */
    NEW,

    /** A finished document was edited; discarding the draft brings its last finished version back. */
    EDITED,
}

/** Reasons a page reorder is rejected. */
enum class PageOrderError : Error {
    /** A position is outside the document's pages. */
    INDEX_OUT_OF_RANGE,

    /** No page with the given id belongs to the document. */
    PAGE_NOT_FOUND,
}

/** Result of removing a page from a document. */
sealed interface PageRemoval {
    /** The remaining [pages], re-indexed from zero. */
    data class PagesRemain(val pages: List<Page>) : PageRemoval

    /** The removed page was the last one, so the document itself is deleted. */
    data object DocumentEmptied : PageRemoval
}

/** Rules that keep a document's page indices contiguous from zero. */
object PageOrder {

    /** True when [pages] have indices 0, 1, 2 and so on with no gaps or duplicates. */
    fun isContiguous(pages: List<Page>): Boolean =
        pages.map { it.index }.sorted() == pages.indices.toList()

    /** [pages] in index order with indices rewritten from zero. */
    fun reindexed(pages: List<Page>): List<Page> =
        pages.sortedBy { it.index }.mapIndexed { index, page -> if (page.index == index) page else page.copy(index = index) }

    /** [pages] with the page at [from] moved to position [to], re-indexed. */
    fun move(pages: List<Page>, from: Int, to: Int): Result<List<Page>, PageOrderError> {
        if (from !in pages.indices || to !in pages.indices) return Result.Error(PageOrderError.INDEX_OUT_OF_RANGE)
        val ordered = pages.sortedBy { it.index }.toMutableList()
        ordered.add(to, ordered.removeAt(from))
        return Result.Success(ordered.mapIndexed { index, page -> if (page.index == index) page else page.copy(index = index) })
    }

    /** [pages] without [pageId]; the document is emptied when it was the last page. */
    fun remove(pages: List<Page>, pageId: PageId): Result<PageRemoval, PageOrderError> {
        if (pages.none { it.id == pageId }) return Result.Error(PageOrderError.PAGE_NOT_FOUND)
        val remaining = pages.filterNot { it.id == pageId }
        return Result.Success(if (remaining.isEmpty()) PageRemoval.DocumentEmptied else PageRemoval.PagesRemain(reindexed(remaining)))
    }
}
