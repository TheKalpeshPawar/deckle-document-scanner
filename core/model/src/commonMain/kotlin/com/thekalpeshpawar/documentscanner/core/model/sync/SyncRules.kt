package com.thekalpeshpawar.documentscanner.core.model.sync

import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion

/** What Drive currently holds for a linked document. */
sealed interface RemoteObservation {
    /** The Drive file exists at [version]. */
    data class Present(val version: DriveVersion) : RemoteObservation

    /** The Drive file no longer exists: deleted on another device or the app data was wiped. */
    data object Missing : RemoteObservation
}

/** The step the sync engine takes for one document. */
sealed interface SyncAction {
    /** Nothing to do. */
    data object None : SyncAction

    /** Upload as a new Drive document: the PDF and the info file. */
    data object UploadNew : SyncAction

    /** Update the linked Drive file: the PDF and the info file when [includesPdf], otherwise only the info file. */
    data class Upload(val includesPdf: Boolean) : SyncAction

    /** Replace this device's version with the Drive version, its originals included. */
    data object ApplyRemote : SyncAction

    /** Both sides changed: the user chooses which version is kept. */
    data object AskUser : SyncAction

    /** The Drive copy is gone: keep the document on this device with sync off. */
    data object BecomeLocalOnly : SyncAction
}

/** What deleting a document removes. */
enum class DeleteScope {
    /** Only this device's copy. */
    THIS_DEVICE,

    /** This device's copy and the linked Drive copy; other devices keep theirs. */
    THIS_DEVICE_AND_DRIVE,
}

/** Which copies of a document exist, shown as badges in the library. */
enum class Badge {
    LOCAL,
    CLOUD,

    /** A copy is on Drive, but the user turned its sync off. */
    SYNC_OFF,
}

/** Decision rules of document sync. */
object SyncRules {

    /** The step for a document in [state], given what Drive holds; [remote] is ignored when not linked. */
    fun decide(state: SyncState, remote: RemoteObservation): SyncAction = when (state) {
        SyncState.LocalOnly -> SyncAction.None
        SyncState.AwaitingFirstUpload -> SyncAction.UploadNew
        is SyncState.Paused -> if (remote == RemoteObservation.Missing) SyncAction.BecomeLocalOnly else SyncAction.None
        is SyncState.Linked -> when (remote) {
            RemoteObservation.Missing -> SyncAction.BecomeLocalOnly
            is RemoteObservation.Present -> decideLinked(state, remote.version)
        }
    }

    /** What is left of [action] while the document is a draft: nothing is uploaded, replaced or asked until it is finished. */
    fun forDraft(action: SyncAction): SyncAction = if (action == SyncAction.BecomeLocalOnly) action else SyncAction.None

    private fun decideLinked(state: SyncState.Linked, remoteVersion: DriveVersion): SyncAction {
        val remoteChanged = remoteVersion != state.syncedVersion
        return when (state.pendingChange) {
            PendingChange.NONE -> if (remoteChanged) SyncAction.ApplyRemote else SyncAction.None
            PendingChange.OCR_TEXT -> if (remoteChanged) SyncAction.ApplyRemote else SyncAction.Upload(includesPdf = false)
            PendingChange.INFO -> if (remoteChanged) SyncAction.AskUser else SyncAction.Upload(includesPdf = false)
            PendingChange.CONTENT -> if (remoteChanged) SyncAction.AskUser else SyncAction.Upload(includesPdf = true)
        }
    }

    /** What deleting a document in [state] removes. */
    fun deleteScope(state: SyncState): DeleteScope =
        if (state is SyncState.Linked) DeleteScope.THIS_DEVICE_AND_DRIVE else DeleteScope.THIS_DEVICE

    /** Badges of a document on this device. */
    fun badges(state: SyncState): Set<Badge> =
        when (state) {
            SyncState.LocalOnly, SyncState.AwaitingFirstUpload -> setOf(Badge.LOCAL)
            is SyncState.Linked -> setOf(Badge.LOCAL, Badge.CLOUD)
            is SyncState.Paused -> setOf(Badge.LOCAL, Badge.SYNC_OFF)
        }

    /** True when "Sync all" applies to a document in [state]: its sync is off. */
    fun isSyncAllCandidate(state: SyncState): Boolean = !state.isSyncOn
}
