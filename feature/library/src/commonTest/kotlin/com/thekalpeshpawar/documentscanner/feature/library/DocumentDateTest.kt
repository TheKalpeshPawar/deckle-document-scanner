package com.thekalpeshpawar.documentscanner.feature.library

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class DocumentDateTest {
    private val berlin = TimeZone.of("Europe/Berlin")

    private fun shown(time: String, now: String, zone: TimeZone = TimeZone.UTC) = DocumentDate.of(Instant.parse(time), Instant.parse(now), zone)

    @Test
    fun `recent changes are counted in minutes`() {
        assertThat(shown("2026-12-27T12:00:00Z", "2026-12-27T12:00:59Z")).isEqualTo(DocumentDate.JustNow)
        assertThat(shown("2026-12-27T12:00:00Z", "2026-12-27T12:01:00Z")).isEqualTo(DocumentDate.MinutesAgo(1))
        assertThat(shown("2026-12-27T23:50:00Z", "2026-12-28T00:49:59Z")).isEqualTo(DocumentDate.MinutesAgo(59))
        assertThat(shown("2026-12-27T12:00:00Z", "2026-12-27T13:00:00Z")).isEqualTo(DocumentDate.Today(LocalTime(12, 0)))
    }

    @Test
    fun `days follow the calendar of the user`() {
        assertThat(shown("2026-12-27T22:59:00Z", "2026-12-28T10:00:00Z", berlin)).isEqualTo(DocumentDate.Yesterday)
        assertThat(shown("2026-12-27T23:01:00Z", "2026-12-28T10:00:00Z", berlin)).isEqualTo(DocumentDate.Today(LocalTime(0, 1)))
        assertThat(shown("2026-03-28T12:00:00Z", "2026-03-29T21:59:00Z", berlin)).isEqualTo(DocumentDate.Yesterday)
        assertThat(shown("2026-12-25T23:59:00Z", "2026-12-27T00:00:00Z")).isEqualTo(DocumentDate.Day(LocalDate(2026, 12, 25), hasYear = false))
    }

    @Test
    fun `year is shown only when it differs`() {
        assertThat(shown("2025-12-31T10:00:00Z", "2026-01-01T12:00:00Z")).isEqualTo(DocumentDate.Yesterday)
        assertThat(shown("2025-12-30T10:00:00Z", "2026-01-01T12:00:00Z")).isEqualTo(DocumentDate.Day(LocalDate(2025, 12, 30), hasYear = true))
    }

    @Test
    fun `clock that was set back shows no negative time`() {
        assertThat(shown("2026-12-27T12:00:30Z", "2026-12-27T12:00:00Z")).isEqualTo(DocumentDate.JustNow)
        assertThat(shown("2026-12-27T15:00:00Z", "2026-12-27T12:00:00Z")).isEqualTo(DocumentDate.Today(LocalTime(15, 0)))
        assertThat(shown("2027-01-02T12:00:00Z", "2026-12-27T12:00:00Z")).isEqualTo(DocumentDate.Day(LocalDate(2027, 1, 2), hasYear = true))
    }
}
