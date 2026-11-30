package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

class DateTextTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val now = Instant.parse("2026-06-15T10:00:00Z")
    private val canary = TimeZone.of("Atlantic/Canary")
    private fun dayOnly(year: Int, month: Int, day: Int) = Deadline.DayOnly(LocalDate(year, month, day))
    private fun dayAndTime(isoInstant: String) = Deadline.DayAndTime(Instant.parse(isoInstant))

    private val shortMonths = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val longMonths = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    // Short format

    @Test
    fun shortFormatUsesTheTwelveSpanishAbbreviatedMonths() {
        for (month in 1..12) {
            assertEquals("15 ${shortMonths[month - 1]}", dayOnly(2026, month, 15).formatShort(now, madrid))
        }
    }

    @Test
    fun shortFormatHasNoLeadingZeroInTheDay() {
        assertEquals("5 mar", dayOnly(2026, 3, 5).formatShort(now, madrid))
        assertEquals("30 nov", dayOnly(2026, 11, 30).formatShort(now, madrid))
    }

    @Test
    fun shortFormatOmitsTheYearWhenItIsTheCurrentYear() {
        assertEquals("30 nov", dayOnly(2026, 11, 30).formatShort(now, madrid))
    }

    @Test
    fun shortFormatShowsTheYearWhenItIsNotTheCurrentYear() {
        assertEquals("30 nov 2027", dayOnly(2027, 11, 30).formatShort(now, madrid))
        assertEquals("30 nov 2025", dayOnly(2025, 11, 30).formatShort(now, madrid))
    }

    @Test
    fun shortFormatShowsTheYearForJanuaryFirstSeenOnDecember31st() {
        val december31st = Instant.parse("2026-12-31T10:00:00Z")

        assertEquals("1 ene 2027", dayOnly(2027, 1, 1).formatShort(december31st, TimeZone.UTC))
    }

    @Test
    fun shortFormatTakesTheCurrentYearInTheGivenTimeZone() {
        val almostNewYear = Instant.parse("2026-12-31T23:30:00Z") // 2027 in Madrid, still 2026 in UTC
        val deadline = dayOnly(2027, 1, 1)

        assertEquals("1 ene", deadline.formatShort(almostNewYear, madrid))
        assertEquals("1 ene 2027", deadline.formatShort(almostNewYear, TimeZone.UTC))
    }

    // Long format

    @Test
    fun longFormatUsesTheTwelveSpanishFullMonths() {
        for (month in 1..12) {
            assertEquals("15 de ${longMonths[month - 1]} de 2026", dayOnly(2026, month, 15).formatLong(now, madrid))
        }
    }

    @Test
    fun longFormatHasNoLeadingZeroInTheDay() {
        assertEquals("5 de marzo de 2026", dayOnly(2026, 3, 5).formatLong(now, madrid))
        assertEquals("30 de noviembre de 2026", dayOnly(2026, 11, 30).formatLong(now, madrid))
    }

    @Test
    fun longFormatAlwaysShowsTheYear() {
        assertEquals("30 de noviembre de 2026", dayOnly(2026, 11, 30).formatLong(now, madrid))
        assertEquals("30 de noviembre de 2027", dayOnly(2027, 11, 30).formatLong(now, madrid))
        assertEquals("30 de noviembre de 2025", dayOnly(2025, 11, 30).formatLong(now, madrid))
    }

    // Day-only deadlines never show a time

    @Test
    fun dayOnlyDeadlinesNeverShowATimeOfDay() {
        val deadline = dayOnly(2026, 11, 30)

        assertFalse(deadline.formatShort(now, madrid).contains(":"))
        assertFalse(deadline.formatLong(now, madrid).contains(":"))
    }

    @Test
    fun dayOnlyDeadlinesDoNotMoveToAnotherDayWhenTheTimeZoneChanges() {
        val zones = listOf(
            madrid,
            canary,
            TimeZone.UTC,
            UtcOffset(hours = 14).asTimeZone(),
            UtcOffset(hours = -12).asTimeZone(),
        )
        val deadline = dayOnly(2026, 11, 30)

        for (zone in zones) {
            assertEquals("30 nov", deadline.formatShort(now, zone), "short format in $zone")
            assertEquals("30 de noviembre de 2026", deadline.formatLong(now, zone), "long format in $zone")
        }
    }

    // Supported range: years 2000 to 2100

    @Test
    fun formatsWorkAtTheStartOfTheSupportedRange() {
        val start = Instant.parse("2000-01-01T12:00:00Z")

        assertEquals("1 ene", dayOnly(2000, 1, 1).formatShort(start, madrid))
        assertEquals("1 de enero de 2000", dayOnly(2000, 1, 1).formatLong(start, madrid))
        assertEquals("1 ene 2000", dayOnly(2000, 1, 1).formatShort(now, madrid))
    }

    @Test
    fun formatsWorkAtTheEndOfTheSupportedRange() {
        val end = Instant.parse("2100-12-31T12:00:00Z")

        assertEquals("31 dic", dayOnly(2100, 12, 31).formatShort(end, madrid))
        assertEquals("31 de diciembre de 2100", dayOnly(2100, 12, 31).formatLong(end, madrid))
        assertEquals("31 dic 2100", dayOnly(2100, 12, 31).formatShort(now, madrid))
    }

    // Deadlines with a time of day: ", HH:mm" in 24 hours, in the time zone of the device

    @Test
    fun shortFormatAddsTheTimeAfterACommaForADayAndTimeDeadline() {
        val deadline = dayAndTime("2026-11-30T09:00:00Z") // 10:00 in Madrid

        assertEquals("30 nov, 10:00", deadline.formatShort(now, madrid))
    }

    @Test
    fun longFormatAddsTheTimeAfterACommaForADayAndTimeDeadline() {
        val deadline = dayAndTime("2026-11-30T09:00:00Z") // 10:00 in Madrid

        assertEquals("30 de noviembre de 2026, 10:00", deadline.formatLong(now, madrid))
    }

    @Test
    fun theTimeComesAfterTheYearWhenTheShortFormatShowsOne() {
        val deadline = dayAndTime("2027-11-30T08:05:00Z") // 09:05 in Madrid

        assertEquals("30 nov 2027, 09:05", deadline.formatShort(now, madrid))
    }

    @Test
    fun hoursAndMinutesAlwaysHaveTwoDigits() {
        assertEquals("30 nov, 09:05", dayAndTime("2026-11-30T08:05:00Z").formatShort(now, madrid))
        assertEquals("30 nov, 10:00", dayAndTime("2026-11-30T09:00:00Z").formatShort(now, madrid))
    }

    @Test
    fun midnightIsShownAsZeroZeroZeroZero() {
        val deadline = dayAndTime("2026-11-29T23:00:00Z") // 00:00 on November 30th in Madrid

        assertEquals("30 nov, 00:00", deadline.formatShort(now, madrid))
        assertEquals("30 de noviembre de 2026, 00:00", deadline.formatLong(now, madrid))
    }

    @Test
    fun theTimeUsesTwentyFourHours() {
        assertEquals("30 nov, 15:30", dayAndTime("2026-11-30T14:30:00Z").formatShort(now, madrid))
        assertEquals("30 nov, 23:59", dayAndTime("2026-11-30T22:59:00Z").formatShort(now, madrid))
    }

    @Test
    fun secondsAreNotShownNorRoundedUp() {
        assertEquals("30 nov, 10:00", dayAndTime("2026-11-30T09:00:59Z").formatShort(now, madrid))
    }

    @Test
    fun madridTenOClockIsNineOClockInTheCanaryIslands() {
        val deadline = dayAndTime("2026-11-30T09:00:00Z")

        assertEquals("30 nov, 10:00", deadline.formatShort(now, madrid))
        assertEquals("30 nov, 09:00", deadline.formatShort(now, canary))
    }

    @Test
    fun theDayChangesWhenTheTimeZoneChangesIt() {
        val deadline = dayAndTime("2026-11-30T23:30:00Z") // 00:30 on December 1st in Madrid

        assertEquals("1 dic, 00:30", deadline.formatShort(now, madrid))
        assertEquals("30 nov, 23:30", deadline.formatShort(now, canary))
    }

    @Test
    fun theYearChangesWhenTheTimeZoneChangesIt() {
        val deadline = dayAndTime("2026-12-31T23:30:00Z") // 00:30 on January 1st 2027 in Madrid

        assertEquals("1 ene 2027, 00:30", deadline.formatShort(now, madrid))
        assertEquals("31 dic, 23:30", deadline.formatShort(now, TimeZone.UTC))
        assertEquals("1 de enero de 2027, 00:30", deadline.formatLong(now, madrid))
    }
}
