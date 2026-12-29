package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import kotlin.test.Test

class SettingsTest {

    @Test
    fun `a user who never answered is asked and nothing is sent`() {
        val consent = TelemetryConsent(crashReportingEnabled = true)
        assertThat(consent.needsPrompt(1)).isTrue()
        assertThat(consent.allowsCrashReporting(1)).isFalse()
    }

    @Test
    fun `a changed consent text asks again and stops reporting until answered`() {
        val consent = TelemetryConsent(crashReportingEnabled = true, consentVersion = 1, decidedAt = T0)
        assertThat(consent.allowsCrashReporting(1)).isTrue()
        assertThat(consent.needsPrompt(2)).isTrue()
        assertThat(consent.allowsCrashReporting(2)).isFalse()
    }

    @Test
    fun `an answered refusal is respected without asking again`() {
        val consent = TelemetryConsent(crashReportingEnabled = false, consentVersion = 1, decidedAt = T0)
        assertThat(consent.needsPrompt(1)).isFalse()
        assertThat(consent.allowsCrashReporting(1)).isFalse()
    }
}
