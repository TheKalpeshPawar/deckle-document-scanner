package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.asEmptyResult
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.database.dao.DocumentDao
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import kotlin.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A document with its pages in page order. */
data class StoredDocument(val document: Document, val pages: List<Page>)

/** Changes of documents that are caused by the sync with Drive and not by the user. */
interface SyncRepository {
    /** Documents that have something to upload; drafts are left out until they are finished. */
    val waitingDocuments: Flow<List<DocumentId>>

    /** All documents on this device. */
    suspend fun documents(): Result<List<Document>, DataError.Local>

    /** The document [id] as it is stored now. */
    suspend fun stored(id: DocumentId): Result<StoredDocument, DataError.Local>

    /**
     * Links the document to the Drive file [fileId], which holds [uploaded] at [version]. Edits that were made since
     * [uploaded] was read keep waiting. Sync stays off when it was turned off in the meantime.
     */
    suspend fun markUploaded(uploaded: StoredDocument, fileId: DriveFileId, version: DriveVersion): EmptyResult<DataError.Local>

    /** Replaces the content of the document [id] by [remote]; its earlier pages are deleted with their images. */
    suspend fun replace(id: DocumentId, remote: StoredDocument): EmptyResult<DataError.Local>

    /** Turns sync off for every document and forgets its Drive file. */
    suspend fun unlinkAll(): EmptyResult<DataError.Local>
}

/** [SyncRepository] backed by the local database and the page images. */
class RoomSyncRepository(private val dao: DocumentDao, private val images: PageImageStore) : SyncRepository {
    override val waitingDocuments: Flow<List<DocumentId>> =
        dao.observeWaitingUploads().distinctUntilChanged().map { it.map(::DocumentId) }

    override suspend fun documents(): Result<List<Document>, DataError.Local> =
        localResult { Result.Success(dao.documents().map { it.toModel() }) }

    override suspend fun stored(id: DocumentId): Result<StoredDocument, DataError.Local> = localResult {
        dao.inTransaction { read(id) }?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)
    }

    override suspend fun markUploaded(
        uploaded: StoredDocument,
        fileId: DriveFileId,
        version: DriveVersion,
    ): EmptyResult<DataError.Local> = localResult {
        dao.inTransaction {
            val row = dao.document(uploaded.document.id.value) ?: return@inTransaction Result.Error(DataError.Local.NOT_FOUND)
            val now = checkNotNull(read(uploaded.document.id))
            val linked = SyncState.Linked(fileId, version, changeSince(uploaded, now))
            val sync = if (now.document.sync.isSyncOn) linked else linked.turnedOff()
            dao.updateDocument(now.document.copy(sync = sync).toEntity(row.rowId))
            dao.savedVersion(row.id)?.let { version ->
                val saved = now.copy(pages = dao.savedPages(row.id).map { it.page.toModel() })
                dao.updateSavedVersion(version.copy(pendingChange = changeSince(uploaded, saved).name))
            }
            Result.Success(Unit)
        }
    }

    override suspend fun replace(id: DocumentId, remote: StoredDocument): EmptyResult<DataError.Local> =
        withContext(NonCancellable) {
            localResult {
                dao.inTransaction {
                    val row = dao.document(id.value) ?: return@inTransaction Result.Error(DataError.Local.NOT_FOUND)
                    val pages = checkNotNull(read(id)).pages + dao.savedPages(id.value).map { it.page.toModel() }
                    val unused = pages.flatMap { listOfNotNull(it.original, it.warped) }
                    dao.deletePages(id.value)
                    dao.deleteSavedVersion(id.value)
                    dao.insertPages(remote.pages.mapIndexed { index, page -> page.copy(documentId = id, index = index).toEntity() })
                    dao.updateDocument(remote.document.copy(id = id).toEntity(row.rowId))
                    Result.Success(unused)
                }
            }.onSuccess { images.delete(it.distinct()) }.asEmptyResult()
        }

    override suspend fun unlinkAll(): EmptyResult<DataError.Local> = localResult {
        dao.unlinkAll()
        Result.Success(Unit)
    }

    private suspend fun read(id: DocumentId): StoredDocument? =
        dao.document(id.value)?.let { row -> StoredDocument(row.toModel(), dao.pages(id.value).map { it.toModel() }) }

    /** The most significant difference between [uploaded] and [now]. */
    private fun changeSince(uploaded: StoredDocument, now: StoredDocument): PendingChange = when {
        uploaded.pages.map(::contentOf) != now.pages.map(::contentOf) -> PendingChange.CONTENT
        uploaded.document.name != now.document.name -> PendingChange.INFO
        now.pages.zip(uploaded.pages).any { (page, before) -> page.ocr is OcrState.Done && page.ocr != before.ocr } -> PendingChange.OCR_TEXT
        else -> PendingChange.NONE
    }

    private fun contentOf(page: Page): Page = page.copy(ocr = OcrState.Pending, updatedAt = Instant.DISTANT_PAST)
}
