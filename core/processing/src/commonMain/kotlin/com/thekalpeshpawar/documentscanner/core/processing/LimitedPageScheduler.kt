package com.thekalpeshpawar.documentscanner.core.processing

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Share of the available memory that page processing may use. */
private const val MEMORY_SHARE = 0.5

/** [PageScheduler] with one queue for all kinds of work; it adds the time of each successful task to [speeds]. */
class LimitedPageScheduler(
    private val limits: ProcessingLimits,
    private val memory: MemoryGauge,
    private val speeds: SpeedStore,
    private val dispatchers: DispatcherProvider,
    timeSource: TimeSource = TimeSource.Monotonic,
) : PageScheduler {
    private val mutex = Mutex()
    private val waiting = mutableListOf<Task>()
    private val running = mutableListOf<Task>()
    private val clock = timeSource.markNow()

    /** Reading of [clock] at the last change of [running]. */
    private var lastChange = Duration.ZERO

    /** Time that has passed for each running task, when tasks that run together divide the time between them. */
    private var sharedTime = Duration.ZERO

    /** Bytes that the running tasks may use together, measured when the first of them starts. */
    private var memoryBudget = 0L

    private val waitingForMemory = MutableStateFlow(false)
    override val isWaitingForMemory: StateFlow<Boolean> = waitingForMemory.asStateFlow()

    override suspend fun <T, E : Error> run(
        kind: WorkKind,
        load: ImageLoad,
        work: suspend () -> Result<T, E>,
    ): Result<T, E> {
        val task = Task(kind, load)
        val result = try {
            updateTasks { waiting += task }
            task.mayStart.await()
            withContext(dispatchers.default) { work() }
        } finally {
            withContext(NonCancellable) {
                updateTasks {
                    waiting -= task
                    if (running.remove(task)) task.time = sharedTime - task.startedAt
                }
            }
        }
        if (result is Result.Success) speeds.add(kind, task.time)
        return result
    }

    private suspend fun updateTasks(change: () -> Unit) = mutex.withLock {
        val now = clock.elapsedNow()
        if (running.isNotEmpty()) sharedTime += (now - lastChange) / running.size
        lastChange = now
        change()
        startTasks()
    }

    /** Starts waiting tasks in order; small images may pass full-size pages that wait for their own limit. */
    private fun startTasks() {
        if (running.isEmpty()) memoryBudget = (memory.availableBytes() * MEMORY_SHARE).toLong()
        var isShortOfMemory = false
        for (task in waiting.sortedBy { it.kind.isBackground }) {
            if (running.size >= limits.tasks) break
            if (task.load.isFullSize && running.count { it.load.isFullSize } >= limits.fullSizePages) continue
            if (running.isNotEmpty() && task.load.bytes > memoryBudget - running.sumOf { it.load.bytes }) {
                isShortOfMemory = true
                break
            }
            waiting -= task
            running += task
            task.startedAt = sharedTime
            task.mayStart.complete(Unit)
        }
        waitingForMemory.value = isShortOfMemory
    }

    private class Task(val kind: WorkKind, val load: ImageLoad) {
        /** Completed when the limits allow the task to run. */
        val mayStart = CompletableDeferred<Unit>()

        /** Shared time at the start. */
        var startedAt = Duration.ZERO

        /** The task's part of the time during which it ran. */
        var time = Duration.ZERO
    }
}
