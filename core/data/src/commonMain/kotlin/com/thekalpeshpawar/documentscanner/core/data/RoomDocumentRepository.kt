package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.common.asEmptyResult
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.database.dao.DocumentDao
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.DraftKind
import com.thekalpeshpawar.documentscanner.core.database.entity.OcrStatus
import com.thekalpeshpawar.documentscanner.core.database.entity.PageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedPageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedVersionEntity
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.document.PageOrder
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.text.TextRules
import kotlin.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** [DocumentRepository] backed by the local database and the page image files. */
class RoomDocumentRepository(
    private val dao: DocumentDao,
    private val images: PageImageStore,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
) : DocumentRepository {
    private val logger = appLogger("Documents")

    override fun observeDocuments(order: DocumentSortOrder): Flow<List<DocumentSummary>> =
        dao.observeSummaries()
            .map { rows -> rows.map { it.toModel() }.sortedWith(order.comparator()) }
            .distinctUntilChanged()
            .flowOn(dispatchers.default)

    override fun observeDocument(id: DocumentId): Flow<Document?> =
        dao.observeDocument(id.value).map { it?.toModel() }.distinctUntilChanged()

    override fun observePages(id: DocumentId): Flow<List<Page>> =
        dao.observePages(id.value)
            .map { rows -> rows.map { it.toModel() } }
            .distinctUntilChanged()
            .flowOn(dispatchers.default)

    override suspend fun page(id: PageId): Result<Page, DataError.Local> = localResult {
        dao.page(id.value)?.let { Result.Success(it.toModel()) } ?: Result.Error(DataError.Local.NOT_FOUND)
    }

    override suspend fun createDocument(document: Document, pages: List<Page>): EmptyResult<DataError.Local> {
        require(pages.isNotEmpty()) { "a document needs at least one page" }
        return localResult {
            dao.insertDocumentWithPages(document.toEntity(), pages.numberedFrom(0, document.id))
            Result.Success(Unit)
        }
    }

    override suspend fun appendPages(id: DocumentId, pages: List<Page>): EmptyResult<DataError.Local> =
        transaction {
            val stored = dao.document(id.value) ?: return@transaction Result.Error(DataError.Local.NOT_FOUND)
            if (pages.isNotEmpty()) {
                keepSavedVersion(stored)
                dao.insertPages(pages.numberedFrom(dao.pages(id.value).size, id))
                saveChange(stored.toModel(), stored.rowId, PendingChange.CONTENT)
            }
            Result.Success(Unit)
        }

    override suspend fun rename(id: DocumentId, name: DocumentName): EmptyResult<DataError.Local> = transaction {
        val stored = dao.document(id.value) ?: return@transaction Result.Error(DataError.Local.NOT_FOUND)
        if (stored.name != name.value) {
            saveChange(stored.toModel().copy(name = name), stored.rowId, PendingChange.INFO)
        }
        Result.Success(Unit)
    }

    override suspend fun updatePage(id: PageId, change: (Page) -> Page): EmptyResult<DataError.Local> = deletingImages {
        val stored = dao.page(id.value) ?: return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        Result.Success(savePages(stored.documentId, listOf(stored), change))
    }

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page): EmptyResult<DataError.Local> = deletingImages {
        if (dao.document(id.value) == null) return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        Result.Success(savePages(id.value, dao.pages(id.value), change))
    }

    /** Applies [change] to the stored [rows] of a document and returns the images they no longer use. */
    private suspend fun savePages(documentId: String, rows: List<PageEntity>, change: (Page) -> Page): List<ImageRef> {
        val changes = rows.mapNotNull { row ->
            val before = row.toModel()
            val after = change(before).copy(id = before.id, documentId = before.documentId, index = before.index)
            if (after == before) null else PageChange(row.rowId, before, after)
        }
        if (changes.isEmpty()) return emptyList()
        val kinds = changes.map { changeKind(it.before, it.after) }
        val kind = listOf(PendingChange.CONTENT, PendingChange.OCR_TEXT).firstOrNull { it in kinds }
        val document = dao.document(documentId)
        if (kind == PendingChange.CONTENT && document != null) keepSavedVersion(document)
        dao.updatePages(changes.map { it.after.toEntity(it.rowId) })
        if (kind != null && document != null) saveChange(document.toModel(), document.rowId, kind)
        return changes.flatMap { it.before.images() - it.after.images().toSet() } - savedImages(documentId)
    }

    override suspend fun movePage(id: DocumentId, from: Int, to: Int): EmptyResult<DataError.Local> = transaction {
        val rows = dao.pages(id.value)
        val moved = PageOrder.move(rows.map { it.toModel() }, from, to).getOrNull()
            ?: return@transaction Result.Error(DataError.Local.NOT_FOUND)
        val positions = moved.associate { it.id.value to it.index }
        val changed = rows.mapNotNull { row ->
            val position = positions.getValue(row.id)
            row.copy(position = position).takeIf { position != row.position }
        }
        val document = dao.document(id.value)
        if (changed.isNotEmpty() && document != null) {
            keepSavedVersion(document)
            dao.updatePages(changed)
            saveChange(document.toModel(), document.rowId, PendingChange.CONTENT)
        }
        Result.Success(Unit)
    }

    override suspend fun deletePage(id: PageId): EmptyResult<DataError.Local> = deletingImages {
        val page = dao.page(id.value) ?: return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        val remaining = dao.pages(page.documentId).filterNot { it.id == page.id }
        if (remaining.isEmpty()) return@deletingImages deleteWithPages(page.documentId)
        val document = dao.document(page.documentId) ?: return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        keepSavedVersion(document)
        dao.deletePage(page.id)
        dao.updatePages(remaining.mapIndexed { index, row -> row.copy(position = index) })
        saveChange(document.toModel(), document.rowId, PendingChange.CONTENT)
        Result.Success(page.toModel().images() - savedImages(page.documentId))
    }

    override suspend fun deleteDocument(id: DocumentId): EmptyResult<DataError.Local> = deletingImages { deleteWithPages(id.value) }

    /** Deletes a document with everything that belongs to it and returns its images. */
    private suspend fun deleteWithPages(documentId: String): Result<List<ImageRef>, DataError.Local> {
        val unused = images(dao.pages(documentId)) + savedImages(documentId)
        return if (dao.deleteDocument(documentId) == 0) Result.Error(DataError.Local.NOT_FOUND) else Result.Success(unused.toList())
    }

    override suspend fun finishDraft(id: DocumentId): EmptyResult<DataError.Local> = deletingImages {
        val stored = dao.document(id.value) ?: return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        val unused = savedImages(id.value) - images(dao.pages(id.value))
        dao.deleteSavedVersion(id.value)
        dao.updateDocument(stored.copy(draft = DraftKind.NONE))
        Result.Success(unused.toList())
    }

    override suspend fun discardDraft(id: DocumentId): EmptyResult<DataError.Local> = deletingImages {
        val stored = dao.document(id.value) ?: return@deletingImages Result.Error(DataError.Local.NOT_FOUND)
        when (stored.draft) {
            DraftKind.NONE -> Result.Success(emptyList())
            DraftKind.NEW -> deleteWithPages(id.value)
            DraftKind.EDITED -> Result.Success(restoreSavedVersion(stored))
        }
    }

    /** Gives [document] its last finished pages and returns the images that only the draft used. */
    private suspend fun restoreSavedVersion(document: DocumentEntity): List<ImageRef> {
        val version = checkNotNull(dao.savedVersion(document.id))
        val pages = dao.savedPages(document.id).map { it.page }
        val unused = images(dao.pages(document.id)) - images(pages)
        dao.deletePages(document.id)
        dao.insertPages(
            pages.map { if (it.ocrStatus == OcrStatus.RUNNING) it.copy(rowId = 0, ocrStatus = OcrStatus.PENDING) else it.copy(rowId = 0) },
        )
        dao.deleteSavedVersion(document.id)
        val pendingChange = (version.pendingChange ?: PendingChange.NONE.name).takeIf { document.sync.driveFileId != null }
        dao.updateDocument(
            document.copy(
                updatedAt = version.updatedAt,
                sync = document.sync.copy(pendingChange = pendingChange),
                draft = DraftKind.NONE,
            ),
        )
        return unused.toList()
    }

    /** Keeps the pages of [document] as its last finished version, when it is not a draft yet. Call it before they change. */
    private suspend fun keepSavedVersion(document: DocumentEntity) {
        if (document.draft != DraftKind.NONE) return
        dao.insertSavedVersion(SavedVersionEntity(document.id, document.updatedAt, document.sync.pendingChange))
        dao.insertSavedPages(dao.pages(document.id).map(::SavedPageEntity))
    }

    /** Images of the last finished version of a draft. */
    private suspend fun savedImages(documentId: String): Set<ImageRef> = images(dao.savedPages(documentId).map { it.page })

    private fun images(pages: List<PageEntity>): Set<ImageRef> = pages.flatMapTo(mutableSetOf()) { it.toModel().images() }

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState): EmptyResult<DataError.Local> =
        transaction {
            val stored = dao.document(id.value) ?: return@transaction Result.Error(DataError.Local.NOT_FOUND)
            val document = stored.toModel()
            val changed = document.copy(sync = change(document.sync)).toEntity(stored.rowId)
            dao.updateDocument(changed)
            if (changed.sync.syncedVersion != stored.sync.syncedVersion) {
                dao.savedVersion(id.value)?.let { dao.updateSavedVersion(it.copy(pendingChange = changed.sync.pendingChange)) }
            }
            Result.Success(Unit)
        }

    private suspend fun saveChange(document: Document, rowId: Long, kind: PendingChange) {
        val updatedAt = if (kind == PendingChange.OCR_TEXT) document.updatedAt else clock.now()
        val changed = document.copy(
            updatedAt = updatedAt,
            sync = document.sync.recordChange(kind),
            draft = if (kind == PendingChange.CONTENT && !document.isDraft) DraftState.EDITED else document.draft,
        )
        dao.updateDocument(changed.toEntity(rowId))
        if (kind == PendingChange.INFO) {
            dao.savedVersion(document.id.value)?.let { version ->
                val pending = version.pendingChange?.let { PendingChange.valueOf(it).merge(kind).name }
                dao.updateSavedVersion(version.copy(updatedAt = updatedAt.toEpochMilliseconds(), pendingChange = pending))
            }
        }
    }

    /** Runs [block] in a transaction and, once it is committed, deletes the image files it returns. */
    private suspend fun deletingImages(
        block: suspend () -> Result<List<ImageRef>, DataError.Local>,
    ): EmptyResult<DataError.Local> = withContext(NonCancellable) {
        transaction(block)
            .onSuccess { unused ->
                images.delete(unused).onFailure { logger.w { "Unused image files were not deleted: $it" } }
            }
            .asEmptyResult()
    }

    private suspend fun <T> transaction(block: suspend () -> Result<T, DataError.Local>): Result<T, DataError.Local> =
        localResult { dao.inTransaction(block) }

    private fun List<Page>.numberedFrom(start: Int, documentId: DocumentId) =
        mapIndexed { offset, page -> page.copy(documentId = documentId, index = start + offset).toEntity() }

    private fun changeKind(before: Page, after: Page): PendingChange = when {
        before.copy(ocr = after.ocr, updatedAt = after.updatedAt) != after -> PendingChange.CONTENT
        after.ocr is OcrState.Done && after.ocr != before.ocr -> PendingChange.OCR_TEXT
        else -> PendingChange.NONE
    }

    private fun Page.images(): List<ImageRef> = listOfNotNull(original, warped)

    private fun DocumentSortOrder.comparator(): Comparator<DocumentSummary> = when (this) {
        DocumentSortOrder.LAST_MODIFIED_DESC -> compareByDescending { it.document.updatedAt }
        DocumentSortOrder.NAME_ASC -> compareBy({ TextRules.foldCase(it.document.name.value) }, { it.document.createdAt })
    }
}

/** A page before and after an edit. */
private class PageChange(val rowId: Long, val before: Page, val after: Page)
