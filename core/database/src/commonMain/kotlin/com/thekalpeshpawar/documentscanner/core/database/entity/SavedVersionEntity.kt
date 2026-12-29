package com.thekalpeshpawar.documentscanner.core.database.entity

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.RoomWarnings

/** Last finished version of a document that is edited; it is deleted together with the document. */
@Entity(
    tableName = "saved_version",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SavedVersionEntity(
    @PrimaryKey val documentId: String,
    /** Milliseconds since the Unix epoch. */
    val updatedAt: Long,
    /** Name of the change of this version that waits for upload, or null when no Drive file belongs to the document. */
    val pendingChange: String?,
)

/** Page of a [SavedVersionEntity]; it is deleted together with it. */
@Suppress(RoomWarnings.PRIMARY_KEY_FROM_EMBEDDED_IS_DROPPED, RoomWarnings.INDEX_FROM_EMBEDDED_ENTITY_IS_DROPPED)
@Entity(
    tableName = "saved_page",
    primaryKeys = ["id"],
    foreignKeys = [
        ForeignKey(
            entity = SavedVersionEntity::class,
            parentColumns = ["documentId"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("documentId", "position")],
)
data class SavedPageEntity(@Embedded val page: PageEntity)
