package com.thekalpeshpawar.documentscanner.feature.conflict

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncConflict
import com.thekalpeshpawar.documentscanner.core.sync.SyncCounts
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.sync.SyncStatus
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A Drive that does nothing but remember what it is asked for; [delete] deletes a document on the device. */
class FakeDriveSync(private val delete: suspend (DocumentId) -> EmptyResult<DataError.Local> = { Result.Success(Unit) }) : DriveSync {
    override val account = MutableStateFlow<ConnectedAccount?>(null)
    override val status = MutableStateFlow(SyncStatus())
    override val cloudEntries = MutableStateFlow(emptyList<CloudEntry>())
    override val counts = MutableStateFlow(SyncCounts())
    override val lastSync = MutableStateFlow<Instant?>(null)
    override val conflicts = MutableStateFlow(emptyList<SyncConflict>())

    override var canChooseConnection = false

    var signInResult: Result<Unit, SignInError> = Result.Success(Unit)
    var refreshResult: Result<Unit, SyncError> = Result.Success(Unit)
    var downloadResult: Result<DocumentId, SyncError> = Result.Success(DocumentId("downloaded"))
    var resolveResult: Result<Unit, SyncError> = Result.Success(Unit)

    /** What was asked for, for example "refresh". */
    val calls = mutableListOf<String>()

    fun signedIn() = ConnectedAccount("1", "name@example.com").also { account.value = it }

    override suspend fun connect(): EmptyResult<SignInError> {
        calls += "connect"
        if (signInResult is Result.Success) signedIn()
        return signInResult
    }

    override suspend fun disconnect(): EmptyResult<SignInError> {
        calls += "disconnect"
        account.value = null
        return Result.Success(Unit)
    }

    override suspend fun refresh(): EmptyResult<SyncError> {
        calls += "refresh"
        return refreshResult
    }

    override suspend fun download(file: DriveFileId): Result<DocumentId, SyncError> {
        calls += "download ${file.value}"
        return downloadResult
    }

    override suspend fun setSync(id: DocumentId, isOn: Boolean) {
        calls += "sync ${id.value} $isOn"
    }

    override suspend fun syncAll() {
        calls += "sync all"
    }

    override suspend fun deleteDocument(id: DocumentId): EmptyResult<DataError.Local> {
        calls += "delete ${id.value}"
        return delete(id)
    }

    override suspend fun resolve(conflict: SyncConflict, keepsThisDevice: Boolean): EmptyResult<SyncError> {
        calls += "resolve ${conflict.id.value} $keepsThisDevice"
        if (resolveResult is Result.Success) conflicts.update { all -> all.filter { it.id != conflict.id } }
        return resolveResult
    }
}
