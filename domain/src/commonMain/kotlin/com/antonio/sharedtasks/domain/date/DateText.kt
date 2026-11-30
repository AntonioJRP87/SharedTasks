package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val shortMonthNames = MonthNames(
    listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"),
)

private val longMonthNames = MonthNames(
    listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    ),
)

private val shortWithoutYear = LocalDate.Format {
    day(Padding.NONE)
    chars(" ")
    monthName(shortMonthNames)
}

private val shortWithYear = LocalDate.Format {
    day(Padding.NONE)
    chars(" ")
    monthName(shortMonthNames)
    chars(" ")
    year()
}

private val long = LocalDate.Format {
    day(Padding.NONE)
    chars(" de ")
    monthName(longMonthNames)
    chars(" de ")
    year()
}

private val time24h = LocalTime.Format {
    hour()
    chars(":")
    minute()
}

/**
 * Short Spanish date, like "30 nov" or "30 nov 2027".
 * The year is left out when it is the same as the year of today, both taken in [zone].
 *
 * A [Deadline.DayAndTime] also gets its time in 24 hours in [zone], like "30 nov, 10:00".
 */
fun Deadline.formatShort(now: Instant, zone: TimeZone): String {
    val moment = dueMoment(zone)
    val currentYear = now.toLocalDateTime(zone).date.year
    val date = if (moment.date.year == currentYear) {
        shortWithoutYear.format(moment.date)
    } else {
        shortWithYear.format(moment.date)
    }
    return date.withTime(moment.time)
}

/**
 * Long Spanish date, like "30 de noviembre de 2026". It always includes the year.
 *
 * A [Deadline.DayAndTime] also gets its time in 24 hours in [zone], like "30 de noviembre de 2026, 10:00".
 */
fun Deadline.formatLong(now: Instant, zone: TimeZone): String {
    val moment = dueMoment(zone)
    return long.format(moment.date).withTime(moment.time)
}

/** The due day as seen in [zone] and, only for a [Deadline.DayAndTime], its local time. */
private class DueMoment(val date: LocalDate, val time: LocalTime?)

private fun Deadline.dueMoment(zone: TimeZone): DueMoment = when (this) {
    is Deadline.DayOnly -> DueMoment(date, time = null)
    is Deadline.DayAndTime -> instant.toLocalDateTime(zone).let { DueMoment(it.date, it.time) }
}

private fun String.withTime(time: LocalTime?): String = if (time == null) this else "$this, ${time24h.format(time)}"
