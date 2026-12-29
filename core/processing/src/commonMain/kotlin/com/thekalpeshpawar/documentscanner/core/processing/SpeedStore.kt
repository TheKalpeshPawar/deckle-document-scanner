package com.thekalpeshpawar.documentscanner.core.processing

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Weight of the newest page in the average time. */
private const val NEWEST_WEIGHT = 0.2

/** The measured processing speed of this device. */
interface SpeedStore {
    /** Average time per page for each kind of work that has been measured. */
    val averages: Flow<Map<WorkKind, Duration>>

    /** Includes the [time] of one page in the average of [kind]. */
    suspend fun add(kind: WorkKind, time: Duration)
}

/** The average time per page after a page that took [time], where recent pages count more. */
internal fun nextAverage(average: Duration?, time: Duration): Duration =
    if (average == null) time else average + (time - average) * NEWEST_WEIGHT

/** [SpeedStore] backed by the preferences file. */
class DataStoreSpeedStore(private val store: DataStore<Preferences>) : SpeedStore {
    override val averages: Flow<Map<WorkKind, Duration>> = store.data.map { stored ->
        WorkKind.entries.mapNotNull { kind -> stored[kind.key]?.let { kind to it.milliseconds } }.toMap()
    }.distinctUntilChanged()

    override suspend fun add(kind: WorkKind, time: Duration) {
        try {
            store.edit { stored ->
                stored[kind.key] = nextAverage(stored[kind.key]?.milliseconds, time).toDouble(DurationUnit.MILLISECONDS)
            }
        } catch (exception: IOException) {
            appLogger("Processing").w(exception) { "The processing speed was not saved" }
        }
    }

    /** Key of the average time in milliseconds, for example `page_time_ocr`. */
    private val WorkKind.key get() = doublePreferencesKey("page_time_${name.lowercase()}")
}
