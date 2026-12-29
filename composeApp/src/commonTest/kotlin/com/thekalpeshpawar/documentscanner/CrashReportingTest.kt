package com.thekalpeshpawar.documentscanner

import assertk.assertThat
import assertk.assertions.containsExactly
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class CrashReportingTest {
    private val consent = MutableStateFlow(TelemetryConsent())
    private val calls = mutableListOf<String>()

    private val settings = object : SettingsRepository {
        override val appPreferences: Flow<AppPreferences> get() = error("not used")
        override val telemetryConsent = consent

        override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) = error("not used")

        override suspend fun setTelemetryConsent(consent: TelemetryConsent) = error("not used")
    }
    private val reporter = object : CrashReporter {
        override fun start() {
            calls += "start"
        }

        override fun stop() {
            calls += "stop"
        }
    }

    private fun answer(isAllowed: Boolean, version: Int = TelemetryConsent.CURRENT_VERSION) =
        TelemetryConsent(isAllowed, version, Instant.fromEpochSeconds(1))

    @Test
    fun reportingRunsOnlyWhileTheCurrentTextIsAccepted() = runBlocking<Unit> {
        val job = launch { followConsent(settings, reporter) }
        listOf(
            answer(isAllowed = true, version = TelemetryConsent.CURRENT_VERSION - 1),
            answer(isAllowed = false),
            answer(isAllowed = true),
            answer(isAllowed = false),
        ).forEach {
            repeat(3) { yield() }
            consent.value = it
        }
        repeat(3) { yield() }
        job.cancel()
        assertThat(calls).containsExactly("stop", "start", "stop")
    }
}
