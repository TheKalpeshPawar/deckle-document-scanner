package com.thekalpeshpawar.documentscanner.core.processing

import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.take

/** Processing time above which the user is warned. */
private val MAX_TIME = 1.minutes

/** Number of pages from which the user is warned while the speed of the device is unknown. */
private const val MAX_PAGES_WITHOUT_SPEED = 20

/** Tells the user that a document takes long on this device. */
data class LargeDocumentWarning(
    /** Expected processing time of the whole document, or null while the speed of the device is unknown. */
    val time: Duration?,
)

/** Estimates how long documents take on this device. */
class LargeDocumentMonitor(
    private val scheduler: PageScheduler,
    private val speeds: SpeedStore,
    private val preferences: Flow<AppPreferences>,
) {
    /**
     * Time for the automatic work on one page, or null until all of it has been measured.
     * Edge detection counts only while it is turned on.
     */
    val timePerPage: Flow<Duration?> = combine(speeds.averages, preferences) { averages, preferences ->
        val times = WorkKind.entries
            .filter { it.isAutomatic && (it != WorkKind.DETECTION || preferences.detectsEdges) }
            .map { averages[it] }
        if (null in times) null else times.filterNotNull().fold(Duration.ZERO, Duration::plus)
    }.distinctUntilChanged()

    /** Emits at most one warning for a scan session, whose document has [pageCount] pages. */
    fun warning(pageCount: Flow<Int>): Flow<LargeDocumentWarning> =
        combine(pageCount, timePerPage, scheduler.isWaitingForMemory) { pages, timePerPage, isWaitingForMemory ->
            val time = timePerPage?.times(pages)
            val takesLong = if (time == null) pages >= MAX_PAGES_WITHOUT_SPEED else time > MAX_TIME
            if (takesLong || (isWaitingForMemory && pages > 0)) LargeDocumentWarning(time) else null
        }.mapNotNull { it }.take(1)
}
