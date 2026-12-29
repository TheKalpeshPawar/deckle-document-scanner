package com.thekalpeshpawar.documentscanner.core.processing

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Uses [dispatcher] for all work. */
class SingleDispatcherProvider(dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val main = dispatcher
    override val default = dispatcher
    override val io = dispatcher
}

/** Keeps the averages in memory and records every added time. */
class FakeSpeedStore(averages: Map<WorkKind, Duration> = emptyMap()) : SpeedStore {
    override val averages = MutableStateFlow(averages)
    val added = mutableListOf<Pair<WorkKind, Duration>>()

    override suspend fun add(kind: WorkKind, time: Duration) {
        added += kind to time
        averages.update { it + (kind to nextAverage(it[kind], time)) }
    }
}

/** Runs everything at once; [isWaitingForMemory] is set by the test. */
class FakePageScheduler : PageScheduler {
    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E> = work()
}
