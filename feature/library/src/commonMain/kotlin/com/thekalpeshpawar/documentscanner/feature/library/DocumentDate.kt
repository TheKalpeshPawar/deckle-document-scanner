package com.thekalpeshpawar.documentscanner.feature.library

import androidx.compose.runtime.Composable
import com.thekalpeshpawar.documentscanner.feature.library.resources.Res
import com.thekalpeshpawar.documentscanner.feature.library.resources.date_this_year
import com.thekalpeshpawar.documentscanner.feature.library.resources.date_with_year
import com.thekalpeshpawar.documentscanner.feature.library.resources.just_now
import com.thekalpeshpawar.documentscanner.feature.library.resources.minutes_ago
import com.thekalpeshpawar.documentscanner.feature.library.resources.months
import com.thekalpeshpawar.documentscanner.feature.library.resources.yesterday
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** Time of the last change of a document, as precise as people need it. */
sealed interface DocumentDate {
    data object JustNow : DocumentDate

    data class MinutesAgo(val minutes: Int) : DocumentDate

    data class Today(val time: LocalTime) : DocumentDate

    data object Yesterday : DocumentDate

    /** An earlier day; its year is shown when [hasYear] is true. */
    data class Day(val date: LocalDate, val hasYear: Boolean) : DocumentDate

    companion object {
        /** How [time] is shown at [now] in [zone]. */
        fun of(time: Instant, now: Instant, zone: TimeZone): DocumentDate {
            val local = time.toLocalDateTime(zone)
            val today = now.toLocalDateTime(zone).date
            val age = now - time
            return when {
                age >= (-1).minutes && age < 1.minutes -> JustNow
                age >= 1.minutes && age < 1.hours -> MinutesAgo(age.inWholeMinutes.toInt())
                local.date == today -> Today(local.time)
                local.date == today.minus(1, DateTimeUnit.DAY) -> Yesterday
                else -> Day(local.date, hasYear = local.year != today.year)
            }
        }
    }
}

/** This date in words, for example "14m ago" or "22 Dec". */
@Composable
internal fun DocumentDate.asString(): String = when (this) {
    DocumentDate.JustNow -> stringResource(Res.string.just_now)
    is DocumentDate.MinutesAgo -> stringResource(Res.string.minutes_ago, minutes)
    is DocumentDate.Today -> "${time.hour.twoDigits()}:${time.minute.twoDigits()}"
    DocumentDate.Yesterday -> stringResource(Res.string.yesterday)
    is DocumentDate.Day -> {
        val month = stringArrayResource(Res.array.months).getOrElse(date.month.number - 1) { date.month.number.toString() }
        if (hasYear) {
            stringResource(Res.string.date_with_year, date.day.toString(), month, date.year.toString())
        } else {
            stringResource(Res.string.date_this_year, date.day.toString(), month)
        }
    }
}

private fun Int.twoDigits() = toString().padStart(2, '0')
