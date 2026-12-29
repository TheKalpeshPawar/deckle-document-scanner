package com.thekalpeshpawar.documentscanner.core.processing

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.coroutines.withContext

class LimitedPageSchedulerTest {
    private val speeds = FakeSpeedStore()
    private val started = mutableListOf<String>()
    private val finished = mutableListOf<String>()

    /** 40 MB. */
    private val page = ImageLoad(2500, 4000)

    /** 4 MB. */
    private val smallCopy = ImageLoad(1000, 1000)

    @Test
    fun tasksAboveTheLimitWaitForAFreePlace() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 2))
        repeat(3) { launchTask(scheduler, "$it") }
        advanceTimeBy(500)
        assertThat(started).containsExactly("0", "1")
        advanceTimeBy(1000)
        assertThat(started).containsExactly("0", "1", "2")
    }

    @Test
    fun smallCopiesPassFullSizePagesThatWaitForTheirOwnLimit() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 7, fullSizePages = 2))
        repeat(3) { launchTask(scheduler, "page $it") }
        launchTask(scheduler, "copy", WorkKind.DETECTION, smallCopy)
        advanceTimeBy(500)
        assertThat(started).containsExactly("page 0", "page 1", "copy")
        assertThat(scheduler.isWaitingForMemory.value).isFalse()
    }

    @Test
    fun runningTasksStayWithinHalfOfTheAvailableMemory() = runTest {
        val scheduler = scheduler(availableBytes = 2 * 2 * page.bytes)
        repeat(3) { launchTask(scheduler, "$it") }
        advanceTimeBy(500)
        assertThat(started).containsExactly("0", "1")
        assertThat(scheduler.isWaitingForMemory.value).isTrue()
        advanceTimeBy(1000)
        assertThat(started).containsExactly("0", "1", "2")
        assertThat(scheduler.isWaitingForMemory.value).isFalse()
    }

    @Test
    fun pageLargerThanTheBudgetRunsAlone() = runTest {
        val scheduler = scheduler(availableBytes = 0)
        repeat(2) { launchTask(scheduler, "$it") }
        advanceTimeBy(500)
        assertThat(started).containsExactly("0")
        advanceTimeBy(1000)
        assertThat(started).containsExactly("0", "1")
    }

    @Test
    fun memoryIsMeasuredAgainWhenWorkStartsAfterAPause() = runTest {
        var available = 0L
        val scheduler = LimitedPageScheduler(ProcessingLimits(4), { available }, speeds, dispatchers(), testTimeSource)
        launchTask(scheduler, "first").join()
        available = 4 * page.bytes
        repeat(2) { launchTask(scheduler, "$it") }
        advanceTimeBy(500)
        assertThat(started).containsExactly("first", "0", "1")
    }

    @Test
    fun userWorkStartsBeforeWaitingTextRecognition() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        listOf("ocr 0", "ocr 1", "ocr 2").forEach { launchTask(scheduler, it, WorkKind.OCR) }
        runCurrent()
        launchTask(scheduler, "warp", WorkKind.WARP)
        launchTask(scheduler, "export", WorkKind.EXPORT)
        advanceTimeBy(10_000)
        assertThat(started).containsExactly("ocr 0", "warp", "export", "ocr 1", "ocr 2")
        assertThat(finished).isEqualTo(started)
    }

    @Test
    fun cancelledWaitingTaskNeverStarts() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        launchTask(scheduler, "first")
        val cancelled = launchTask(scheduler, "cancelled")
        launchTask(scheduler, "last")
        runCurrent()
        cancelled.cancel()
        advanceTimeBy(5000)
        assertThat(started).containsExactly("first", "last")
    }

    @Test
    fun cancelledRunningTaskStopsAndFreesItsPlace() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        val cancelled = launchTask(scheduler, "cancelled")
        launchTask(scheduler, "next")
        advanceTimeBy(300)
        cancelled.cancel()
        runCurrent()
        assertThat(started).containsExactly("cancelled", "next")
        advanceTimeBy(5000)
        assertThat(finished).containsExactly("next")
        assertThat(speeds.added).containsExactly(WorkKind.WARP to 1.seconds)
    }

    @Test
    fun workThatThrowsFreesItsPlace() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        assertFailsWith<IllegalStateException> {
            scheduler.run<Unit, DataError.Local>(WorkKind.WARP, page) { error("broken") }
        }
        launchTask(scheduler, "next")
        runCurrent()
        assertThat(started).containsExactly("next")
    }

    @Test
    fun failedPageDoesNotCountForTheSpeed() = runTest {
        val scheduler = scheduler()
        val result = scheduler.run<Unit, _>(WorkKind.WARP, page) { Result.Error(DataError.Local.NOT_FOUND) }
        assertThat(result).isEqualTo(Result.Error(DataError.Local.NOT_FOUND))
        assertThat(speeds.added).isEmpty()
    }

    @Test
    fun tasksThatRunTogetherDivideTheTime() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 2))
        launchTask(scheduler, "long", WorkKind.OCR, duration = 1000)
        launchTask(scheduler, "short", WorkKind.WARP, duration = 400)
        advanceTimeBy(2000)
        assertThat(speeds.added).containsExactly(WorkKind.WARP to 200.milliseconds, WorkKind.OCR to 800.milliseconds)
    }

    @Test
    fun waitingTimeDoesNotCountForTheSpeed() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        launchTask(scheduler, "first", WorkKind.WARP)
        launchTask(scheduler, "second", WorkKind.OCR, duration = 300)
        advanceTimeBy(2000)
        assertThat(speeds.added).containsExactly(WorkKind.WARP to 1.seconds, WorkKind.OCR to 300.milliseconds)
    }

    @Test
    fun progressKeepsPageOrderAndContinuesAfterAFailure() = runTest {
        val durations = listOf(900L, 100L, 500L)
        val progress = scheduler().runAll(WorkKind.EXPORT, durations, { smallCopy }) { duration ->
            delay(duration)
            if (duration == 100L) Result.Error(DataError.Local.DISK_FULL) else Result.Success(duration)
        }.toList()
        assertThat(progress.map { it.finished }).containsExactly(0, 1, 2, 3)
        assertThat(progress.map { it.isComplete }).containsExactly(false, false, false, true)
        assertThat(progress[1].results).containsExactly(null, Result.Error(DataError.Local.DISK_FULL), null)
        assertThat(progress.last().results)
            .containsExactly(Result.Success(900L), Result.Error(DataError.Local.DISK_FULL), Result.Success(500L))
    }

    @Test
    fun documentWithoutPagesIsCompleteAtOnce() = runTest {
        val progress = scheduler().runAll<Int, Int, DataError.Local>(WorkKind.EXPORT, emptyList(), { page }) { Result.Success(it) }.toList()
        assertThat(progress.map { it.isComplete }).containsExactly(true)
    }

    @Test
    fun stoppingTheProgressStopsTheRemainingPages() = runTest {
        val scheduler = scheduler(ProcessingLimits(tasks = 1))
        scheduler.runAll<_, _, DataError.Local>(WorkKind.EXPORT, listOf("0", "1", "2"), { page }) {
            started += it
            delay(1000)
            Result.Success(it)
        }.first { it.finished == 1 }
        assertThat(currentTime).isEqualTo(1000)
        advanceTimeBy(5000)
        assertThat(started.size).isBetween(1, 2)
        launchTask(scheduler, "next").join()
        assertThat(finished).containsExactly("next")
    }

    @Test
    fun limitsHoldOnRealThreadsWithCancelledTasks() = runTest {
        val scheduler = LimitedPageScheduler(ProcessingLimits(6, 2), { 2 * 100_000_000L }, speeds, DefaultDispatcherProvider())
        val lock = Mutex()
        val running = mutableListOf<ImageLoad>()
        val violations = mutableListOf<List<ImageLoad>>()
        withContext(Dispatchers.Default) {
            val jobs = List(400) { index ->
                val load = if (index % 3 == 0) page else smallCopy
                launch {
                    scheduler.run<Unit, DataError.Local>(WorkKind.entries[index % 5], load) {
                        lock.withLock {
                            running += load
                            if (running.size > 6 || running.count { it.isFullSize } > 2 || running.sumOf { it.bytes } > 100_000_000L) {
                                violations += running.toList()
                            }
                        }
                        try {
                            delay(1)
                        } finally {
                            withContext(kotlinx.coroutines.NonCancellable) { lock.withLock { running -= load } }
                        }
                        Result.Success(Unit)
                    }
                }
            }
            jobs.filterIndexed { index, _ -> index % 7 == 0 }.forEach { it.cancel() }
            jobs.joinAll()
        }
        assertThat(violations).isEmpty()
        assertThat(running).isEmpty()
        assertThat(scheduler.isWaitingForMemory.value).isFalse()
    }

    private fun TestScope.dispatchers() = SingleDispatcherProvider(StandardTestDispatcher(testScheduler))

    private fun TestScope.scheduler(
        limits: ProcessingLimits = ProcessingLimits(tasks = 4),
        availableBytes: Long = Long.MAX_VALUE,
    ) = LimitedPageScheduler(limits, { availableBytes }, speeds, dispatchers(), testTimeSource)

    private fun CoroutineScope.launchTask(
        scheduler: PageScheduler,
        name: String,
        kind: WorkKind = WorkKind.WARP,
        load: ImageLoad = page,
        duration: Long = 1000,
    ): Job = launch {
        scheduler.run<Unit, DataError.Local>(kind, load) {
            started += name
            delay(duration)
            finished += name
            Result.Success(Unit)
        }
    }
}
