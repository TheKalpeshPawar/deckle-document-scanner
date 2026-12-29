package com.thekalpeshpawar.documentscanner.core.database.dao

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Query
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import kotlinx.coroutines.flow.Flow

/** First character of a match inside [PageMatchRow.snippet]. */
const val MATCH_START = '\u0002'

/** Character after a match inside [PageMatchRow.snippet]. */
const val MATCH_END = '\u0003'

/** A page whose text matches a query. */
data class PageMatchRow(
    @Embedded val document: DocumentEntity,
    val pageId: String,
    val position: Int,
    /** Text around the match, with each match between [MATCH_START] and [MATCH_END]. */
    val snippet: String,
)

/** Searches names and recognised text; queries come from [matchExpression]. */
@Dao
interface SearchDao {
    @Query(
        """
        SELECT document.* FROM document_fts JOIN document ON document.rowId = document_fts.rowid
        WHERE document_fts MATCH :match ORDER BY document_fts.rank
        """,
    )
    fun observeNameMatches(match: String): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT document.*, page.id AS pageId, page.position AS position,
            snippet(page_fts, 0, char(2), char(3), '…', 16) AS snippet
        FROM page_fts
        JOIN page ON page.rowId = page_fts.rowid
        JOIN document ON document.id = page.documentId
        WHERE page_fts MATCH :match ORDER BY page_fts.rank
        """,
    )
    fun observePageMatches(match: String): Flow<List<PageMatchRow>>

    @Query("SELECT COUNT(*) FROM page WHERE ocrStatus != 'DONE'")
    fun observeUnrecognisedPageCount(): Flow<Int>
}
