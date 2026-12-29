package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

val billId = DocumentId("bill")

val start: Instant = Instant.fromEpochSeconds(0)

/** A page without edits whose id is [name]. */
fun pageOf(name: String): Page =
    Page.captured(PageId(name), billId, 0, ImageRef("pages/$name/original.jpg"), CropQuad.FULL, start)

/** One document in memory with a page for each of [names]. */
class FakeDocuments(vararg names: String) : DocumentRepository {
    val document = MutableStateFlow<Document?>(
        Document(billId, DocumentName.create("Bill").getOrNull()!!, start, start, SyncState.LocalOnly),
    )
    val pages = MutableStateFlow(names.map(::pageOf))

    /** Error of every following edit, or null. */
    var error: DataError.Local? = null

    /** Edits wait until this is completed. */
    var gate = CompletableDeferred(Unit)

    val ids: List<String> get() = pages.value.map { it.id.value }

    private suspend fun edit(change: () -> Unit): EmptyResult<DataError.Local> {
        gate.await()
        error?.let { return Result.Error(it) }
        change()
        return Result.Success(Unit)
    }

    override fun observeDocument(id: DocumentId): Flow<Document?> = document

    override fun observePages(id: DocumentId): Flow<List<Page>> = pages

    override suspend fun page(id: PageId): Result<Page, DataError.Local> =
        pages.value.firstOrNull { it.id == id }?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun appendPages(id: DocumentId, pages: List<Page>) = edit { this.pages.update { it + pages } }

    override suspend fun rename(id: DocumentId, name: DocumentName) = edit { document.update { it?.copy(name = name) } }

    override suspend fun updatePage(id: PageId, change: (Page) -> Page) =
        edit { pages.update { all -> all.map { if (it.id == id) change(it) else it } } }

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page) = edit { pages.value = pages.value.map(change) }

    override suspend fun movePage(id: DocumentId, from: Int, to: Int) = edit { pages.update { it.moved(from, to) } }

    override suspend fun deletePage(id: PageId) = edit { pages.update { all -> all.filter { it.id != id } } }

    override suspend fun deleteDocument(id: DocumentId) = edit {
        document.value = null
        pages.value = emptyList()
    }

    override fun observeDocuments(order: DocumentSortOrder) = error("not used")

    override suspend fun createDocument(document: Document, pages: List<Page>) = error("not used")

    override suspend fun finishDraft(id: DocumentId) = edit { document.update { it?.copy(draft = DraftState.NONE) } }

    override suspend fun discardDraft(id: DocumentId) = edit {
        if (document.value?.draft == DraftState.NEW) document.value = null else document.update { it?.copy(draft = DraftState.NONE) }
    }

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState) = error("not used")
}

/** Previews that show nothing. */
class FakePreviews(var isReadable: Boolean = true) : EditorPreviews {
    override suspend fun load(page: Page, maxEdge: Int): ImageBitmap? = null

    override suspend fun isAnyReadable(pages: List<Page>) = isReadable
}
