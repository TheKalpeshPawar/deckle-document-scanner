package com.thekalpeshpawar.documentscanner.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.thekalpeshpawar.documentscanner.core.database.entity.CloudEntryEntity
import kotlinx.coroutines.flow.Flow

/** Reads and writes the list of documents that exist only on Drive. */
@Dao
interface CloudEntryDao {
    @Query("SELECT * FROM cloud_entry")
    fun observeAll(): Flow<List<CloudEntryEntity>>

    @Insert
    suspend fun insertAll(entries: List<CloudEntryEntity>)

    @Query("DELETE FROM cloud_entry")
    suspend fun deleteAll()

    @Query("DELETE FROM cloud_entry WHERE fileId = :fileId")
    suspend fun delete(fileId: String)

    /** Replaces the whole list with [entries]. */
    @Transaction
    suspend fun replaceAll(entries: List<CloudEntryEntity>) {
        deleteAll()
        insertAll(entries)
    }
}
