package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.database.dao.DocumentSummaryRow
import com.thekalpeshpawar.documentscanner.core.database.entity.CloudEntryEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.DraftKind
import com.thekalpeshpawar.documentscanner.core.database.entity.OcrStatus
import com.thekalpeshpawar.documentscanner.core.database.entity.PageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.QuadColumns
import com.thekalpeshpawar.documentscanner.core.database.entity.SyncColumns
import com.thekalpeshpawar.documentscanner.core.database.entity.SyncMode
import com.thekalpeshpawar.documentscanner.core.database.entity.TransformColumns
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.time.Instant

internal fun DocumentSummaryRow.toModel() = DocumentSummary(document.toModel(), pageCount, firstPage.page.toModel())

internal fun DocumentEntity.toModel() = Document(
    id = DocumentId(id),
    name = storedName(name),
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt),
    sync = sync.toModel(),
    draft = DraftState.valueOf(draft.name),
)

internal fun Document.toEntity(rowId: Long = 0) = DocumentEntity(
    rowId = rowId,
    id = id.value,
    name = name.value,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds(),
    sync = sync.toColumns(),
    draft = DraftKind.valueOf(draft.name),
)

internal fun PageEntity.toModel() = Page(
    id = PageId(id),
    documentId = DocumentId(documentId),
    index = position,
    original = ImageRef(originalPath),
    cropQuad = crop.toModel(),
    warped = warpedPath?.let(::ImageRef),
    transform = transform.toModel(),
    ocr = when (ocrStatus) {
        OcrStatus.PENDING -> OcrState.Pending
        OcrStatus.RUNNING -> OcrState.Running
        OcrStatus.DONE -> OcrState.Done(ocrText.orEmpty())
        OcrStatus.FAILED -> OcrState.Failed
    },
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt),
)

internal fun Page.toEntity(rowId: Long = 0) = PageEntity(
    rowId = rowId,
    id = id.value,
    documentId = documentId.value,
    position = index,
    originalPath = original.path,
    warpedPath = warped?.path,
    crop = cropQuad.toColumns(),
    transform = transform.toColumns(),
    ocrStatus = when (ocr) {
        OcrState.Pending -> OcrStatus.PENDING
        OcrState.Running -> OcrStatus.RUNNING
        is OcrState.Done -> OcrStatus.DONE
        OcrState.Failed -> OcrStatus.FAILED
    },
    ocrText = (ocr as? OcrState.Done)?.text,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds(),
)

internal fun CloudEntryEntity.toModel() =
    CloudEntry(DriveFileId(fileId), DriveVersion(version), storedName(name), pageCount)

internal fun CloudEntry.toEntity() = CloudEntryEntity(fileId.value, version.value, name.value, pageCount)

private fun storedName(name: String): DocumentName =
    checkNotNull(DocumentName.create(name).getOrNull()) { "stored name must be valid" }

private fun SyncColumns.toModel(): SyncState = when (syncMode) {
    SyncMode.LOCAL_ONLY -> SyncState.LocalOnly
    SyncMode.AWAITING_FIRST_UPLOAD -> SyncState.AwaitingFirstUpload
    SyncMode.LINKED -> SyncState.Linked(
        fileId = DriveFileId(checkNotNull(driveFileId)),
        syncedVersion = DriveVersion(checkNotNull(syncedVersion)),
        pendingChange = PendingChange.valueOf(checkNotNull(pendingChange)),
    )
    SyncMode.PAUSED -> SyncState.Paused(
        fileId = DriveFileId(checkNotNull(driveFileId)),
        syncedVersion = DriveVersion(checkNotNull(syncedVersion)),
        pendingChange = PendingChange.valueOf(checkNotNull(pendingChange)),
    )
}

private fun SyncState.toColumns(): SyncColumns = when (this) {
    SyncState.LocalOnly -> SyncColumns(SyncMode.LOCAL_ONLY)
    SyncState.AwaitingFirstUpload -> SyncColumns(SyncMode.AWAITING_FIRST_UPLOAD)
    is SyncState.Linked -> SyncColumns(SyncMode.LINKED, fileId.value, syncedVersion.value, pendingChange.name)
    is SyncState.Paused -> SyncColumns(SyncMode.PAUSED, fileId.value, syncedVersion.value, pendingChange.name)
}

private fun QuadColumns.toModel(): CropQuad {
    val corners = listOf(
        NormalizedPoint(topLeftX, topLeftY),
        NormalizedPoint(topRightX, topRightY),
        NormalizedPoint(bottomRightX, bottomRightY),
        NormalizedPoint(bottomLeftX, bottomLeftY),
    )
    return checkNotNull(CropQuad.ordered(corners).getOrNull()) { "stored corners must be valid" }
}

private fun CropQuad.toColumns() = QuadColumns(
    topLeftX = topLeft.x,
    topLeftY = topLeft.y,
    topRightX = topRight.x,
    topRightY = topRight.y,
    bottomRightX = bottomRight.x,
    bottomRightY = bottomRight.y,
    bottomLeftX = bottomLeft.x,
    bottomLeftY = bottomLeft.y,
)

private fun TransformColumns.toModel() = PageTransform(
    keystone = Keystone(keystone.toModel()),
    fineRotation = checkNotNull(FineRotation.create(fineRotation).getOrNull()) { "stored angle must be valid" },
    rotation = Rotation.fromDegrees(rotation),
    flipHorizontal = flipHorizontal,
    flipVertical = flipVertical,
    filter = PageFilter.valueOf(filter),
)

private fun PageTransform.toColumns() = TransformColumns(
    rotation = rotation.degrees,
    flipHorizontal = flipHorizontal,
    flipVertical = flipVertical,
    filter = filter.name,
    fineRotation = fineRotation.degrees,
    keystone = keystone.target.toColumns(),
)
