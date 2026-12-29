package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.data.CloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.datastore.SyncDataSource
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How many documents are where. */
data class SyncCounts(
    /** Documents with a copy on Drive, also those that are not on this device. */
    val onDrive: Int = 0,
    /** Finished documents on this device whose sync is off. */
    val unsynced: Int = 0,
)

/** Everything the screens need to sync documents with the user's Google Drive. */
interface DriveSync {
    /** The connected account, or null. */
    val account: Flow<ConnectedAccount?>
    val status: Flow<SyncStatus>

    /** Documents that are only on Drive. */
    val cloudEntries: Flow<List<CloudEntry>>
    val counts: Flow<SyncCounts>

    /** Time of the last complete sync, or null. */
    val lastSync: Flow<Instant?>

    /** Documents that were changed on two devices and wait for a decision of the user. */
    val conflicts: Flow<List<SyncConflict>>

    /** True when the user can choose the connections over which documents are synced. */
    val canChooseConnection: Boolean

    /** Lets the user choose a Google account; [refresh] fetches its documents afterwards. */
    suspend fun connect(): EmptyResult<SignInError>

    /** Forgets the account. All documents stay, on this device and on Drive. */
    suspend fun disconnect(): EmptyResult<SignInError>

    /** Uploads changes, applies those of other devices, and fetches the list of documents on Drive. */
    suspend fun refresh(): EmptyResult<SyncError>

    /** Brings the document [file] from Drive to this device. */
    suspend fun download(file: DriveFileId): Result<DocumentId, SyncError>

    /** Turns sync on or off for the document [id]. */
    suspend fun setSync(id: DocumentId, isOn: Boolean)

    /** Turns sync on for all finished documents whose sync is off. */
    suspend fun syncAll()

    /** Deletes the document [id] on this device, and its copy on Drive when sync is on. */
    suspend fun deleteDocument(id: DocumentId): EmptyResult<DataError.Local>

    /** Ends [conflict] by deleting the version on Drive when [keepsThisDevice] is true, and the one of this device otherwise. */
    suspend fun resolve(conflict: SyncConflict, keepsThisDevice: Boolean): EmptyResult<SyncError>
}

/** [DriveSync] with the [engine]; work that was started continues in [scope] when a screen is closed. */
class EngineDriveSync(
    private val engine: SyncEngine,
    private val auth: DriveAuthClient,
    private val documents: DocumentRepository,
    private val cloud: CloudEntryRepository,
    private val notes: SyncDataSource,
    private val gate: SyncGate,
    private val scope: CoroutineScope,
) : DriveSync {
    override val account: Flow<ConnectedAccount?> get() = auth.account
    override val status: Flow<SyncStatus> get() = engine.status
    override val cloudEntries: Flow<List<CloudEntry>> get() = cloud.entries
    override val lastSync: Flow<Instant?> get() = notes.lastSync
    override val canChooseConnection: Boolean get() = gate.isChoosable

    private val local = documents.observeDocuments(DocumentSortOrder.LAST_MODIFIED_DESC)

    override val counts: Flow<SyncCounts> = combine(local, cloud.entries) { local, entries ->
        SyncCounts(
            onDrive = local.count { it.document.sync.driveFile != null } + entries.size,
            unsynced = local.count { !it.document.sync.isSyncOn && !it.document.isDraft },
        )
    }.distinctUntilChanged()

    override val conflicts: Flow<List<SyncConflict>> = engine.status.map { it.conflicts.values.toList() }.distinctUntilChanged()

    override suspend fun connect(): EmptyResult<SignInError> {
        val before = auth.account.first()
        return when (val signedIn = auth.signIn()) {
            is Result.Error -> signedIn
            is Result.Success -> {
                if (before != null && before.accountId != signedIn.data.accountId) engine.forgetAccount()
                Result.Success(Unit)
            }
        }
    }

    override suspend fun disconnect(): EmptyResult<SignInError> = inApp { auth.signOut().onSuccess { engine.forgetAccount() } }

    override suspend fun refresh(): EmptyResult<SyncError> = inApp { sync() }

    override suspend fun download(file: DriveFileId): Result<DocumentId, SyncError> = inApp { engine.download(file) }

    override suspend fun setSync(id: DocumentId, isOn: Boolean) {
        if (isOn) engine.turnOn(id) else engine.turnOff(id)
        if (isOn) startSync()
    }

    override suspend fun syncAll() {
        engine.turnOnAll()
        startSync()
    }

    /** Starts a complete sync, because documents that were paused may have changed on Drive. */
    private fun startSync() {
        scope.launch { sync() }
    }

    private suspend fun sync(): EmptyResult<SyncError> = gate.whileOpen { engine.sync() } ?: Result.Error(SyncError.WAITS_FOR_WIFI)

    override suspend fun deleteDocument(id: DocumentId): EmptyResult<DataError.Local> {
        documents.observeDocument(id).first()?.let { engine.deleteOnDrive(it) }
        return documents.deleteDocument(id).onSuccess { engine.forget(id) }
    }

    override suspend fun resolve(conflict: SyncConflict, keepsThisDevice: Boolean): EmptyResult<SyncError> =
        inApp { engine.resolve(conflict, keepsThisDevice) }

    private suspend fun <T> inApp(work: suspend () -> T): T = scope.async { work() }.await()
}
