package com.thekalpeshpawar.documentscanner.core.processing

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class LargeDocumentMonitorTest {
    private val scheduler = FakePageScheduler()
    private val preferences = MutableStateFlow(AppPreferences())
    private val pageCount = MutableStateFlow(0)

    /** 2 seconds of automatic work per page, of which detection takes 500 milliseconds. */
    private val measured = mapOf(
        WorkKind.DETECTION to 500.milliseconds,
        WorkKind.WARP to 500.milliseconds,
        WorkKind.OCR to 1.seconds,
        WorkKind.EXPORT to 100.seconds,
        WorkKind.PREVIEW to 100.seconds,
    )

    @Test
    fun warningAppearsAboveOneMinuteAndOnlyOnce() = runTest {
        val warnings = collectWarnings(measured)
        pageCount.value = 30
        assertThat(warnings).isEmpty()
        pageCount.value = 31
        pageCount.value = 90
        pageCount.value = 10
        pageCount.value = 31
        assertThat(warnings).containsExactly(LargeDocumentWarning(62.seconds))
    }

    @Test
    fun unknownSpeedFallsBackToTwentyPages() = runTest {
        val warnings = collectWarnings(measured - WorkKind.OCR)
        pageCount.value = 19
        assertThat(warnings).isEmpty()
        pageCount.value = 20
        assertThat(warnings).containsExactly(LargeDocumentWarning(null))
    }

    @Test
    fun fastDeviceIsNotWarnedAtTwentyPages() = runTest {
        val warnings = collectWarnings(measured)
        pageCount.value = 20
        assertThat(warnings).isEmpty()
    }

    @Test
    fun detectionCountsOnlyWhileItIsTurnedOn() = runTest {
        val monitor = monitor(measured)
        assertThat(monitor.timePerPage.first()).isEqualTo(2.seconds)
        preferences.value = AppPreferences(detectsEdges = false)
        assertThat(monitor.timePerPage.first()).isEqualTo(1500.milliseconds)
    }

    @Test
    fun unmeasuredDetectionIsIgnoredWhileItIsTurnedOff() = runTest {
        val monitor = monitor(measured - WorkKind.DETECTION)
        assertThat(monitor.timePerPage.first()).isNull()
        preferences.value = AppPreferences(detectsEdges = false)
        assertThat(monitor.timePerPage.first()).isEqualTo(1500.milliseconds)
    }

    @Test
    fun waitingForMemoryWarnsOnceTheDocumentHasAPage() = runTest {
        val warnings = collectWarnings(measured)
        scheduler.isWaitingForMemory.value = true
        assertThat(warnings).isEmpty()
        pageCount.value = 1
        assertThat(warnings).containsExactly(LargeDocumentWarning(2.seconds))
    }

    private fun monitor(averages: Map<WorkKind, Duration>) = LargeDocumentMonitor(scheduler, FakeSpeedStore(averages), preferences)

    private fun TestScope.collectWarnings(averages: Map<WorkKind, Duration>): List<LargeDocumentWarning> {
        val warnings = mutableListOf<LargeDocumentWarning>()
        val warning: Flow<LargeDocumentWarning> = monitor(averages).warning(pageCount)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { warning.collect { warnings += it } }
        return warnings
    }
}
