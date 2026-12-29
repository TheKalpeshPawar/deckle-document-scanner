package com.thekalpeshpawar.documentscanner.feature.conflict

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.sync.ConflictVersion
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncConflict
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** One of the two versions that the user can keep. */
data class VersionUi(
    val name: String,
    val pageCount: Int,
    /** Time of its last edit, for example "2026-12-28 09:14", or null when it is unknown. */
    val editedAt: String?,
)

/** A document whose two versions the user chooses between. */
data class ConflictUi(
    val onThisDevice: VersionUi,
    val onDrive: VersionUi,
    /** True when the version of this device is chosen, false for the one on Drive, null before the choice. */
    val keepsThisDevice: Boolean? = null,
    /** True while the other version is being replaced. */
    val isWorking: Boolean = false,
    val error: UiText? = null,
)

/** Asks about one conflict after the other which version is kept. */
class ConflictViewModel(private val sync: DriveSync, private val timeZone: () -> TimeZone) : ViewModel() {
    private val answer = MutableStateFlow(Answer())

    /** For each document that is decided later, the number of the sync that found its conflict. */
    private val postponed = MutableStateFlow(emptyMap<DocumentId, Int>())

    private val current: StateFlow<SyncConflict?> = combine(sync.conflicts, postponed) { conflicts, postponed ->
        conflicts.firstOrNull { postponed[it.id] != it.foundIn }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The conflict to show now, or null. */
    val state: StateFlow<ConflictUi?> = combine(current, answer) { conflict, answer ->
        conflict?.let { toUi(it, answer.takeIf { answer.isFor(conflict) } ?: Answer()) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onChoose(keepsThisDevice: Boolean) {
        val conflict = current.value ?: return
        if (state.value?.isWorking == false) answer.value = Answer(conflict, keepsThisDevice)
    }

    /** Keeps the chosen version and deletes the other one. */
    fun onConfirm() {
        val conflict = current.value ?: return
        val chosen = answer.value.takeIf { it.isFor(conflict) && !it.isWorking } ?: return
        val keepsThisDevice = chosen.keepsThisDevice ?: return
        answer.value = chosen.copy(isWorking = true, error = null)
        viewModelScope.launch {
            val result = sync.resolve(conflict, keepsThisDevice)
            answer.update { it.copy(isWorking = false, error = (result as? Result.Error)?.error?.toUiText()) }
        }
    }

    /** Hides the question until the next complete sync. */
    fun onLater() {
        val conflict = current.value ?: return
        if (state.value?.isWorking == false) postponed.update { it + (conflict.id to conflict.foundIn) }
    }

    private fun toUi(conflict: SyncConflict, answer: Answer) = ConflictUi(
        onThisDevice = conflict.onThisDevice.toUi(),
        onDrive = conflict.onDrive.toUi(),
        keepsThisDevice = answer.keepsThisDevice,
        isWorking = answer.isWorking,
        error = answer.error,
    )

    private fun ConflictVersion.toUi() = VersionUi(name, pageCount, editedAt?.toText())

    private fun Instant.toText(): String = toLocalDateTime(timeZone()).let { "${it.date} ${it.time.toString().take(5)}" }

    /** What the user chose for [conflict]. */
    private data class Answer(
        val conflict: SyncConflict? = null,
        val keepsThisDevice: Boolean? = null,
        val isWorking: Boolean = false,
        val error: UiText? = null,
    ) {
        /** True when this answer is about the same two versions as [other]. */
        fun isFor(other: SyncConflict): Boolean = conflict?.id == other.id && conflict.driveVersion == other.driveVersion
    }
}
