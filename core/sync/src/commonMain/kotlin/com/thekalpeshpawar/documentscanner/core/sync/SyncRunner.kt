package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.data.SyncRepository
import com.thekalpeshpawar.documentscanner.core.datastore.SyncDataSource
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull

/** Time without uploading after a change, so that several edits are uploaded together. */
private val EDIT_PAUSE = 5.seconds

/** Time until a failed upload is tried again; it doubles up to [LONGEST_RETRY_PAUSE]. */
private val RETRY_PAUSE = 30.seconds
private val LONGEST_RETRY_PAUSE = 15.minutes

/** The changes on this device that Drive does not have yet. */
interface PendingUploads {
    /** True while an account is connected and changes can be uploaded without asking the user. */
    val isWaiting: Flow<Boolean>

    /** Uploads all of them now. */
    suspend fun upload(): EmptyResult<SyncError>
}

/** Uploads changed documents and makes up for deletions while an account is connected and [gate] is open. */
class SyncRunner(
    private val engine: SyncEngine,
    sync: SyncRepository,
    auth: DriveAuthClient,
    notes: SyncDataSource,
    private val gate: SyncGate,
    private val editPause: Duration = EDIT_PAUSE,
    private val retryPause: Duration = RETRY_PAUSE,
) : PendingUploads {
    /** Ids of the documents and files that wait. */
    private val waiting: Flow<Set<String>> =
        combine(auth.account, sync.waitingDocuments, notes.waitingDeletions, engine.status) { account, documents, deletions, status ->
            if (account == null) emptySet() else ((documents - status.conflicts.keys).map { it.value } + deletions.map { it.value }).toSet()
        }.distinctUntilChanged()

    override val isWaiting: Flow<Boolean> = waiting.map { it.isNotEmpty() }.distinctUntilChanged()

    override suspend fun upload(): EmptyResult<SyncError> = when {
        !isWaiting.first() -> Result.Success(Unit)
        else -> gate.whileOpen { engine.sync(onlyUploads = true) } ?: Result.Error(SyncError.WAITS_FOR_WIFI)
    }

    /** Uploads changes until the caller is cancelled. It must run only once at a time. */
    suspend fun run(): Nothing = coroutineScope {
        val waiting = waiting.stateIn(this)
        var pause = retryPause
        while (true) {
            val current = waiting.first { it.isNotEmpty() }
            gate.isOpen.first { it }
            delay(editPause)
            when (val result = upload()) {
                is Result.Success -> pause = retryPause
                is Result.Error -> if (result.error != SyncError.WAITS_FOR_WIFI) {
                    withTimeoutOrNull(pause) { waiting.first { it != current } }
                    pause = minOf(pause * 2, LONGEST_RETRY_PAUSE)
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("the runner never ends")
    }
}
