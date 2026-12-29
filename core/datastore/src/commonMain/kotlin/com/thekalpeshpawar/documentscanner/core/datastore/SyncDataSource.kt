package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val SEPARATOR = "="

/** Notes of the sync that must survive the end of the app. */
class SyncDataSource(private val store: DataStore<Preferences>) {
    /** Time of the last complete sync, or null. */
    val lastSync: Flow<Instant?> = store.data.map { it[LAST_SYNC]?.let(Instant::fromEpochMilliseconds) }.distinctUntilChanged()

    /** Random id of this installation, which marks its uploads. */
    suspend fun installationId(): String {
        store.data.first()[INSTALLATION]?.let { return it }
        return checkNotNull(store.edit { if (it[INSTALLATION] == null) it[INSTALLATION] = Uuid.random().toString() }[INSTALLATION])
    }

    /** The Drive file reserved for the first upload of [document], or null. */
    suspend fun reservedFile(document: DocumentId): DriveFileId? =
        store.data.first()[RESERVED].orEmpty().firstOrNull { it.startsWith(document.value + SEPARATOR) }
            ?.let { DriveFileId(it.substringAfter(SEPARATOR)) }

    /** Reserves [file] for the first upload of [document], or forgets the reservation when it is null. */
    suspend fun reserveFile(document: DocumentId, file: DriveFileId?) {
        store.edit { stored ->
            val others = stored[RESERVED].orEmpty().filterNot { it.startsWith(document.value + SEPARATOR) }
            stored[RESERVED] = (others + listOfNotNull(file?.let { document.value + SEPARATOR + it.value })).toSet()
        }
    }

    /** Drive documents that were deleted here and may still exist on Drive. */
    val waitingDeletions: Flow<Set<DriveFileId>> =
        store.data.map { stored -> stored[DELETIONS].orEmpty().mapTo(mutableSetOf(), ::DriveFileId) }.distinctUntilChanged()

    suspend fun addDeletion(file: DriveFileId) = change(DELETIONS) { it + file.value }

    suspend fun removeDeletion(file: DriveFileId) = change(DELETIONS) { it - file.value }

    suspend fun setLastSync(time: Instant) {
        store.edit { it[LAST_SYNC] = time.toEpochMilliseconds() }
    }

    /** Forgets everything that belongs to the connected account. */
    suspend fun clear() {
        store.edit { stored -> listOf(RESERVED, DELETIONS, LAST_SYNC).forEach { stored.remove(it) } }
    }

    private suspend fun change(key: Preferences.Key<Set<String>>, change: (Set<String>) -> Set<String>) {
        store.edit { it[key] = change(it[key].orEmpty()) }
    }

    private companion object {
        val INSTALLATION = stringPreferencesKey("sync_installation")
        val RESERVED = stringSetPreferencesKey("sync_reserved_files")
        val DELETIONS = stringSetPreferencesKey("sync_waiting_deletions")
        val LAST_SYNC = longPreferencesKey("sync_last_time")
    }
}
