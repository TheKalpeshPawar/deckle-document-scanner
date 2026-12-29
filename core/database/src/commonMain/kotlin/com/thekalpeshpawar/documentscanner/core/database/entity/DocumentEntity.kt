package com.thekalpeshpawar.documentscanner.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.FtsOptions
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Row of a document stored on this device. */
@Entity(tableName = "document", indices = [Index("id", unique = true), Index("driveFileId", unique = true)])
data class DocumentEntity(
    /** Integer key that links the row to its search index entry. */
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    /** The document's UUID. */
    val id: String,
    val name: String,
    /** Milliseconds since the Unix epoch. */
    val createdAt: Long,
    /** Milliseconds since the Unix epoch. */
    val updatedAt: Long,
    @Embedded val sync: SyncColumns = SyncColumns(),
    @ColumnInfo(defaultValue = "NONE") val draft: DraftKind = DraftKind.NONE,
)

/** Sync state of a document; the last three values are set only when a Drive file belongs to it. */
data class SyncColumns(
    val syncMode: SyncMode = SyncMode.LOCAL_ONLY,
    val driveFileId: String? = null,
    val syncedVersion: Long? = null,
    /** Name of the change waiting for upload. */
    val pendingChange: String? = null,
)

/** Whether a document is unfinished: never finished yet, or edited after it was finished. */
enum class DraftKind { NONE, NEW, EDITED }

/** Kind of sync state a document is in. */
enum class SyncMode { LOCAL_ONLY, AWAITING_FIRST_UPLOAD, LINKED, PAUSED }

/** Search index over document names. */
@Entity(tableName = "document_fts")
@Fts5(
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics", "2", "categories", "'L* N* Co Mc Mn'"],
    contentEntity = DocumentEntity::class,
    contentRowId = "rowId",
)
data class DocumentFtsEntity(val name: String)
