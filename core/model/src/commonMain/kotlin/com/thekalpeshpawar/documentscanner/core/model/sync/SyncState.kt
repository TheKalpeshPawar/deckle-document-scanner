package com.thekalpeshpawar.documentscanner.core.model.sync

import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion

/** Kind of local change waiting to be uploaded, ordered from least to most significant. */
enum class PendingChange {
    /** Nothing changed since the last sync. */
    NONE,

    /** Only recognised text changed; never causes a conflict. */
    OCR_TEXT,

    /** The name changed; only the info file is uploaded. */
    INFO,

    /** Page content changed; the PDF and the info file are uploaded. */
    CONTENT,
    ;

    /** The more significant of this change and [other]. */
    fun merge(other: PendingChange): PendingChange = if (other.ordinal > ordinal) other else this
}

/** How a document on this device relates to Google Drive. */
sealed interface SyncState {
    /** Sync is off; the document is only on this device. */
    data object LocalOnly : SyncState

    /** Sync was turned on and the document has not been uploaded yet. */
    data object AwaitingFirstUpload : SyncState

    /** Sync is on and the document is linked to Drive file [fileId], last synced at [syncedVersion]. */
    data class Linked(
        val fileId: DriveFileId,
        val syncedVersion: DriveVersion,
        val pendingChange: PendingChange,
    ) : SyncState

    /**
     * The user turned sync off. The document still belongs to Drive file [fileId], but nothing is uploaded and changes of
     * other devices are not applied until sync is turned on again.
     */
    data class Paused(
        val fileId: DriveFileId,
        val syncedVersion: DriveVersion,
        val pendingChange: PendingChange,
    ) : SyncState

    /** True when the sync switch is on. */
    val isSyncOn: Boolean get() = this == AwaitingFirstUpload || this is Linked

    /** The Drive file that belongs to the document, or null. */
    val driveFile: DriveFileId?
        get() = when (this) {
            LocalOnly, AwaitingFirstUpload -> null
            is Linked -> fileId
            is Paused -> fileId
        }

    /** This state after a local change of kind [change]; only documents with a Drive file track changes. */
    fun recordChange(change: PendingChange): SyncState = when (this) {
        LocalOnly, AwaitingFirstUpload -> this
        is Linked -> copy(pendingChange = pendingChange.merge(change))
        is Paused -> copy(pendingChange = pendingChange.merge(change))
    }

    /** This state after the user turns sync on. */
    fun turnedOn(): SyncState = when (this) {
        LocalOnly -> AwaitingFirstUpload
        is Paused -> Linked(fileId, syncedVersion, pendingChange)
        AwaitingFirstUpload, is Linked -> this
    }

    /** This state after the user turns sync off; the Drive file is remembered and left alone. */
    fun turnedOff(): SyncState = when (this) {
        LocalOnly, AwaitingFirstUpload -> LocalOnly
        is Linked -> Paused(fileId, syncedVersion, pendingChange)
        is Paused -> this
    }

    /** This state after an upload created or updated Drive file [fileId] at [version]. */
    fun uploaded(fileId: DriveFileId, version: DriveVersion): SyncState = Linked(fileId, version, PendingChange.NONE)

    companion object {
        /** State of a document just downloaded from Drive: linked, with nothing to upload. */
        fun downloaded(fileId: DriveFileId, version: DriveVersion): SyncState = Linked(fileId, version, PendingChange.NONE)
    }
}
