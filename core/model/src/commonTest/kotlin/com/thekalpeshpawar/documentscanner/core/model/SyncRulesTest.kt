package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.model.sync.DeleteScope
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.RemoteObservation
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncAction
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncRules
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import kotlin.test.Test

class SyncRulesTest {

    private val file = DriveFileId("f1")

    private fun linked(version: Long, change: PendingChange) = SyncState.Linked(file, DriveVersion(version), change)

    private val same = RemoteObservation.Present(DriveVersion(5))
    private val changed = RemoteObservation.Present(DriveVersion(6))

    @Test
    fun `documents with sync off never act and new syncs upload as new`() {
        assertThat(SyncRules.decide(SyncState.LocalOnly, changed)).isEqualTo(SyncAction.None)
        assertThat(SyncRules.decide(SyncState.AwaitingFirstUpload, RemoteObservation.Missing)).isEqualTo(SyncAction.UploadNew)
    }

    @Test
    fun `when Drive is unchanged, the local change decides what is uploaded`() {
        assertThat(SyncRules.decide(linked(5, PendingChange.NONE), same)).isEqualTo(SyncAction.None)
        assertThat(SyncRules.decide(linked(5, PendingChange.OCR_TEXT), same)).isEqualTo(SyncAction.Upload(includesPdf = false))
        assertThat(SyncRules.decide(linked(5, PendingChange.INFO), same)).isEqualTo(SyncAction.Upload(includesPdf = false))
        assertThat(SyncRules.decide(linked(5, PendingChange.CONTENT), same)).isEqualTo(SyncAction.Upload(includesPdf = true))
    }

    @Test
    fun `when Drive changed, only real local edits conflict`() {
        assertThat(SyncRules.decide(linked(5, PendingChange.NONE), changed)).isEqualTo(SyncAction.ApplyRemote)
        assertThat(SyncRules.decide(linked(5, PendingChange.OCR_TEXT), changed)).isEqualTo(SyncAction.ApplyRemote)
        assertThat(SyncRules.decide(linked(5, PendingChange.INFO), changed)).isEqualTo(SyncAction.AskUser)
        assertThat(SyncRules.decide(linked(5, PendingChange.CONTENT), changed)).isEqualTo(SyncAction.AskUser)
    }

    @Test
    fun `a Drive version lower than the synced one still counts as a change`() {
        assertThat(SyncRules.decide(linked(5, PendingChange.NONE), RemoteObservation.Present(DriveVersion(4))))
            .isEqualTo(SyncAction.ApplyRemote)
    }

    @Test
    fun `a missing Drive copy keeps the document locally even with unsynced edits`() {
        PendingChange.entries.forEach { change ->
            assertThat(SyncRules.decide(linked(5, change), RemoteObservation.Missing), name = "$change").isEqualTo(SyncAction.BecomeLocalOnly)
        }
    }

    @Test
    fun `local changes merge to the most significant kind`() {
        val state = linked(5, PendingChange.NONE).recordChange(PendingChange.CONTENT).recordChange(PendingChange.OCR_TEXT)
        assertThat((state as SyncState.Linked).pendingChange).isEqualTo(PendingChange.CONTENT)
    }

    @Test
    fun `documents that are not linked do not track changes`() {
        assertThat(SyncState.LocalOnly.recordChange(PendingChange.CONTENT)).isEqualTo(SyncState.LocalOnly)
        assertThat(SyncState.AwaitingFirstUpload.recordChange(PendingChange.INFO)).isEqualTo(SyncState.AwaitingFirstUpload)
    }

    @Test
    fun `turning sync off pauses a linked document, and on continues where it was`() {
        assertThat(SyncState.LocalOnly.turnedOn()).isEqualTo(SyncState.AwaitingFirstUpload)
        assertThat(linked(5, PendingChange.INFO).turnedOn()).isEqualTo(linked(5, PendingChange.INFO))
        val paused = linked(5, PendingChange.INFO).turnedOff()
        assertThat(paused.isSyncOn).isFalse()
        assertThat(paused.turnedOff()).isEqualTo(paused)
        assertThat(paused.turnedOn()).isEqualTo(linked(5, PendingChange.INFO))
        assertThat(paused.recordChange(PendingChange.CONTENT).turnedOn()).isEqualTo(linked(5, PendingChange.CONTENT))
        assertThat(SyncRules.decide(paused, RemoteObservation.Present(DriveVersion(9)))).isEqualTo(SyncAction.None)
        assertThat(SyncRules.decide(paused, RemoteObservation.Missing)).isEqualTo(SyncAction.BecomeLocalOnly)
        assertThat(SyncRules.badges(paused)).containsExactlyInAnyOrder(Badge.LOCAL, Badge.SYNC_OFF)
        assertThat(SyncRules.deleteScope(paused)).isEqualTo(DeleteScope.THIS_DEVICE)
        assertThat(SyncRules.isSyncAllCandidate(paused)).isTrue()
        assertThat(SyncState.AwaitingFirstUpload.turnedOff()).isEqualTo(SyncState.LocalOnly)
        assertThat(SyncState.LocalOnly.isSyncOn).isFalse()
        assertThat(SyncState.AwaitingFirstUpload.isSyncOn).isTrue()
    }

    @Test
    fun `an upload links the document with nothing pending`() {
        assertThat(SyncState.AwaitingFirstUpload.uploaded(file, DriveVersion(1))).isEqualTo(linked(1, PendingChange.NONE))
        assertThat(SyncState.downloaded(file, DriveVersion(9))).isEqualTo(linked(9, PendingChange.NONE))
    }

    @Test
    fun `deleting removes the Drive copy only for linked documents`() {
        assertThat(SyncRules.deleteScope(linked(5, PendingChange.NONE))).isEqualTo(DeleteScope.THIS_DEVICE_AND_DRIVE)
        assertThat(SyncRules.deleteScope(SyncState.LocalOnly)).isEqualTo(DeleteScope.THIS_DEVICE)
        assertThat(SyncRules.deleteScope(SyncState.AwaitingFirstUpload)).isEqualTo(DeleteScope.THIS_DEVICE)
    }

    @Test
    fun `badges show which copies exist and sync all targets documents whose sync is off`() {
        assertThat(SyncRules.badges(linked(5, PendingChange.NONE))).containsExactlyInAnyOrder(Badge.LOCAL, Badge.CLOUD)
        assertThat(SyncRules.badges(SyncState.LocalOnly)).containsExactlyInAnyOrder(Badge.LOCAL)
        assertThat(SyncRules.badges(SyncState.AwaitingFirstUpload)).containsExactlyInAnyOrder(Badge.LOCAL)
        assertThat(SyncRules.isSyncAllCandidate(SyncState.LocalOnly)).isTrue()
        assertThat(SyncRules.isSyncAllCandidate(SyncState.AwaitingFirstUpload)).isFalse()
        assertThat(SyncRules.isSyncAllCandidate(linked(5, PendingChange.NONE))).isFalse()
    }
}
