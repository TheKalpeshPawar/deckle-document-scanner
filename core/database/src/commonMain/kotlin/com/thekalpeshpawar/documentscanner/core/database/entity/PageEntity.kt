package com.thekalpeshpawar.documentscanner.core.database.entity

import androidx.room3.DatabaseView
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Fts5
import androidx.room3.FtsOptions
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Row of a page; it is deleted together with its document. */
@Entity(
    tableName = "page",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("id", unique = true), Index("documentId", "position"), Index("ocrStatus")],
)
data class PageEntity(
    /** Integer key that links the row to its search index entry. */
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    /** The page's UUID. */
    val id: String,
    val documentId: String,
    /** Place in the document, counted from zero. */
    val position: Int,
    /** Path relative to the app's image folder, always with `/`, for example `pages/3f2c/original.jpg`. */
    val originalPath: String,
    /** Path in the same form as [originalPath], or null before cropping. */
    val warpedPath: String?,
    @Embedded val crop: QuadColumns,
    @Embedded val transform: TransformColumns,
    val ocrStatus: OcrStatus,
    /** Recognised text, set only when [ocrStatus] is [OcrStatus.DONE]. */
    val ocrText: String?,
    /** Milliseconds since the Unix epoch. */
    val createdAt: Long,
    /** Milliseconds since the Unix epoch. */
    val updatedAt: Long,
)

/** Four corners in the order used by the page model, each value from 0 to 1. */
data class QuadColumns(
    val topLeftX: Float,
    val topLeftY: Float,
    val topRightX: Float,
    val topRightY: Float,
    val bottomRightX: Float,
    val bottomRightY: Float,
    val bottomLeftX: Float,
    val bottomLeftY: Float,
)

/** Edits applied to the page image. */
data class TransformColumns(
    /** Clockwise degrees: 0, 90, 180 or 270. */
    val rotation: Int,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean,
    /** Name of the filter, for example `GRAYSCALE`. */
    val filter: String,
    /** Straightening angle in degrees. */
    val fineRotation: Float,
    /** Target corners of the keystone correction. */
    @Embedded(prefix = "keystone_") val keystone: QuadColumns,
)

/** Progress of text recognition on a page. */
enum class OcrStatus { PENDING, RUNNING, DONE, FAILED }

/** Search index over recognised page text. */
@Entity(tableName = "page_fts")
@Fts5(
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics", "2", "categories", "'L* N* Co Mc Mn'"],
    contentEntity = PageEntity::class,
    contentRowId = "rowId",
)
data class PageFtsEntity(val ocrText: String?)

/** First page of every document. */
@DatabaseView(viewName = "first_page", value = "SELECT * FROM page WHERE position = 0")
data class FirstPageView(@Embedded val page: PageEntity)
