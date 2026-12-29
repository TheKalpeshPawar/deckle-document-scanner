package com.thekalpeshpawar.documentscanner

import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The crash reporting of a platform; it is off until [start] is called. */
interface CrashReporter {
    fun start()

    /** Stops sending; it does nothing while the reporting is off. */
    fun stop()
}

/** Turns [reporter] on and off with the user's consent, for as long as the caller runs. */
suspend fun followConsent(settings: SettingsRepository, reporter: CrashReporter) {
    settings.telemetryConsent
        .map { it.allowsCrashReporting(TelemetryConsent.CURRENT_VERSION) }
        .distinctUntilChanged()
        .collect { isAllowed -> if (isAllowed) reporter.start() else reporter.stop() }
}
