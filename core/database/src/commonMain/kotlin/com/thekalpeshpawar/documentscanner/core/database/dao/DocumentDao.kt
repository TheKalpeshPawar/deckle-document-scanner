package com.thekalpeshpawar.documentscanner.core.database.dao

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Relation
import androidx.room3.Transaction
import androidx.room3.Update
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.FirstPageView
import com.thekalpeshpawar.documentscanner.core.database.entity.PageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedPageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedVersionEntity
import kotlinx.coroutines.flow.Flow

/** A document with its page count and first page. */
data class DocumentSummaryRow(
    @Embedded val document: DocumentEntity,
    val pageCount: Int,
    @Relation(parentColumns = ["id"], entityColumns = ["documentId"]) val firstPage: FirstPageView,
)

/** Reads and writes documents and their pages. */
@Dao
interface DocumentDao {
    @Transaction
    @Query(
        """
        SELECT document.*, COUNT(page.rowId) AS pageCount
        FROM document JOIN page ON page.documentId = document.id
        GROUP BY document.rowId
        """,
    )
    fun observeSummaries(): Flow<List<DocumentSummaryRow>>

    @Query("SELECT * FROM document WHERE id = :id")
    fun observeDocument(id: String): Flow<DocumentEntity?>

    @Query("SELECT * FROM page WHERE documentId = :documentId ORDER BY position")
    fun observePages(documentId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM document WHERE id = :id")
    suspend fun document(id: String): DocumentEntity?

    @Query("SELECT * FROM page WHERE id = :id")
    suspend fun page(id: String): PageEntity?

    @Query("SELECT * FROM page WHERE documentId = :documentId ORDER BY position")
    suspend fun pages(documentId: String): List<PageEntity>

    @Insert
    suspend fun insertDocument(document: DocumentEntity)

    @Insert
    suspend fun insertPages(pages: List<PageEntity>)

    @Transaction
    suspend fun insertDocumentWithPages(document: DocumentEntity, pages: List<PageEntity>) {
        insertDocument(document)
        insertPages(pages)
    }

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Update
    suspend fun updatePages(pages: List<PageEntity>)

    @Query("SELECT id FROM page WHERE ocrStatus = 'PENDING' ORDER BY rowId")
    fun observeWaitingPages(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM page WHERE ocrStatus IN ('PENDING', 'RUNNING')")
    fun observeUnfinishedPageCount(): Flow<Int>

    @Query("UPDATE page SET ocrStatus = 'PENDING' WHERE ocrStatus = 'RUNNING'")
    suspend fun resetInterruptedPages()

    @Query("SELECT * FROM document")
    suspend fun documents(): List<DocumentEntity>

    @Query(
        """
        SELECT id FROM document
        WHERE draft = 'NONE' AND (syncMode = 'AWAITING_FIRST_UPLOAD' OR (syncMode = 'LINKED' AND pendingChange != 'NONE'))
        ORDER BY rowId
        """,
    )
    fun observeWaitingUploads(): Flow<List<String>>

    @Query("UPDATE document SET syncMode = 'LOCAL_ONLY', driveFileId = NULL, syncedVersion = NULL, pendingChange = NULL")
    suspend fun unlinkAll()

    @Insert
    suspend fun insertSavedVersion(version: SavedVersionEntity)

    @Insert
    suspend fun insertSavedPages(pages: List<SavedPageEntity>)

    @Update
    suspend fun updateSavedVersion(version: SavedVersionEntity)

    @Query("SELECT * FROM saved_version WHERE documentId = :documentId")
    suspend fun savedVersion(documentId: String): SavedVersionEntity?

    @Query("SELECT * FROM saved_page WHERE documentId = :documentId ORDER BY position")
    suspend fun savedPages(documentId: String): List<SavedPageEntity>

    @Query("DELETE FROM saved_version WHERE documentId = :documentId")
    suspend fun deleteSavedVersion(documentId: String)

    @Query("DELETE FROM page WHERE documentId = :documentId")
    suspend fun deletePages(documentId: String)

    @Query("DELETE FROM document WHERE id = :id")
    suspend fun deleteDocument(id: String): Int

    /** Runs [block] in one transaction; it is rolled back when [block] throws. */
    @Transaction
    suspend fun <T> inTransaction(block: suspend () -> T): T = block()

    @Query("DELETE FROM page WHERE id = :id")
    suspend fun deletePage(id: String): Int
}
