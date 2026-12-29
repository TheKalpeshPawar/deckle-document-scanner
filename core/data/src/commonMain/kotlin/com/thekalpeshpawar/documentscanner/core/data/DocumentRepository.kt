package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlinx.coroutines.flow.Flow

/**
 * The documents and pages on this device. Edits also record what a linked document has to upload. An edit of the pages
 * makes a finished document a draft and keeps its last finished version; a new name does neither.
 */
interface DocumentRepository {
    /** All documents in [order]. */
    fun observeDocuments(order: DocumentSortOrder): Flow<List<DocumentSummary>>

    /** One document, or null when it does not exist. */
    fun observeDocument(id: DocumentId): Flow<Document?>

    /** The pages of a document in page order. */
    fun observePages(id: DocumentId): Flow<List<Page>>

    /** One page as it is stored now. */
    suspend fun page(id: PageId): Result<Page, DataError.Local>

    /** Saves a new document with at least one page; the pages are numbered in list order. */
    suspend fun createDocument(document: Document, pages: List<Page>): EmptyResult<DataError.Local>

    /** Adds [pages] at the end of a document. */
    suspend fun appendPages(id: DocumentId, pages: List<Page>): EmptyResult<DataError.Local>

    suspend fun rename(id: DocumentId, name: DocumentName): EmptyResult<DataError.Local>

    /**
     * Saves the result of applying [change] to the stored page; its id, document and index stay the same.
     * Image files the page no longer uses are deleted.
     */
    suspend fun updatePage(id: PageId, change: (Page) -> Page): EmptyResult<DataError.Local>

    /** Saves the result of applying [change] to every page of a document, all or none, like [updatePage]. */
    suspend fun updatePages(id: DocumentId, change: (Page) -> Page): EmptyResult<DataError.Local>

    /** Moves the page at index [from] to index [to]. */
    suspend fun movePage(id: DocumentId, from: Int, to: Int): EmptyResult<DataError.Local>

    /** Deletes a page with its image files, and its document when it was the last one. */
    suspend fun deletePage(id: PageId): EmptyResult<DataError.Local>

    /** Deletes a document with its pages and their image files. */
    suspend fun deleteDocument(id: DocumentId): EmptyResult<DataError.Local>

    /** Ends the draft of a document, so that its changes can be uploaded. The version of before is deleted. */
    suspend fun finishDraft(id: DocumentId): EmptyResult<DataError.Local>

    /** Brings back the last finished pages of a draft, or deletes the document when it was never finished. */
    suspend fun discardDraft(id: DocumentId): EmptyResult<DataError.Local>

    /** Saves the result of applying [change] to the document's sync state. */
    suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState): EmptyResult<DataError.Local>
}
