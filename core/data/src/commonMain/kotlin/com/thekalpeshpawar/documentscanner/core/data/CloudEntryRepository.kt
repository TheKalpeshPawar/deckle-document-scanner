package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.database.dao.CloudEntryDao
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The documents that were only on Drive at the last refresh. */
interface CloudEntryRepository {
    val entries: Flow<List<CloudEntry>>

    /** Replaces the whole list; an empty list clears it. */
    suspend fun replaceAll(entries: List<CloudEntry>): EmptyResult<DataError.Local>

    /** Removes one entry, for example after its download. */
    suspend fun remove(fileId: DriveFileId): EmptyResult<DataError.Local>
}

/** [CloudEntryRepository] backed by the local database. */
class RoomCloudEntryRepository(private val dao: CloudEntryDao) : CloudEntryRepository {
    override val entries: Flow<List<CloudEntry>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override suspend fun replaceAll(entries: List<CloudEntry>): EmptyResult<DataError.Local> = localResult {
        dao.replaceAll(entries.map { it.toEntity() })
        Result.Success(Unit)
    }

    override suspend fun remove(fileId: DriveFileId): EmptyResult<DataError.Local> = localResult {
        dao.delete(fileId.value)
        Result.Success(Unit)
    }
}
