package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DeadlineStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DeadlineStatusEdgeCasesTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private fun dayOnly(year: Int, month: Int, day: Int) = Deadline.DayOnly(LocalDate(year, month, day))
    private fun dayAndTime(isoInstant: String) = Deadline.DayAndTime(Instant.parse(isoInstant))
    private fun status(days: Int, overdue: Boolean) = DeadlineStatus(days, overdue)

    // Month and year boundaries

    @Test
    fun lastDayOfTheYearToFirstDayOfTheNextOneIsOneDay() {
        val now = Instant.parse("2026-12-31T10:00:00Z")

        assertEquals(status(1, false), dayOnly(2027, 1, 1).status(now, madrid))
    }

    @Test
    fun lastDayOfAMonthToFirstDayOfTheNextOneIsOneDay() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        assertEquals(status(1, false), dayOnly(2026, 12, 1).status(now, madrid))
    }

    @Test
    fun overdueAcrossTheYearBoundaryCountsCalendarDays() {
        val now = Instant.parse("2027-01-02T10:00:00Z")

        assertEquals(status(-2, true), dayOnly(2026, 12, 31).status(now, madrid))
    }

    // Leap years

    @Test
    fun february28thToMarch1stIsTwoDaysInALeapYear() {
        val now = Instant.parse("2028-02-28T10:00:00Z")

        assertEquals(status(2, false), dayOnly(2028, 3, 1).status(now, madrid))
    }

    @Test
    fun february28thToMarch1stIsOneDayInANonLeapYear() {
        val now = Instant.parse("2027-02-28T10:00:00Z")

        assertEquals(status(1, false), dayOnly(2027, 3, 1).status(now, madrid))
    }

    // Daylight saving time in Europe/Madrid (2026: clocks go forward on March 29th and back on October 25th)

    @Test
    fun daysSpanningTheSpringClockChangeAreCountedAsCalendarDays() {
        val now = Instant.parse("2026-03-28T08:00:00Z") // 09:00 on March 28th (CET)
        val deadline = dayAndTime("2026-03-30T07:00:00Z") // 09:00 on March 30th (CEST): same local time, only 47 hours later

        assertEquals(status(2, false), deadline.status(now, madrid))
    }

    @Test
    fun theTwentyThreeHourDayDoesNotShiftADayOnlyDeadline() {
        val now = Instant.parse("2026-03-29T21:30:00Z") // 23:30 on March 29th (CEST)

        assertEquals(status(1, false), dayOnly(2026, 3, 30).status(now, madrid))
    }

    @Test
    fun daysWithinTheTwentyFiveHourAutumnDayAreStillTheSameDay() {
        val now = Instant.parse("2026-10-24T22:00:00Z") // 00:00 on October 25th (CEST)
        val deadline = dayAndTime("2026-10-25T22:30:00Z") // 23:30 on October 25th (CET): 24.5 hours later

        assertEquals(status(0, false), deadline.status(now, madrid))
    }

    @Test
    fun theTwentyFiveHourDayDoesNotShiftADayOnlyDeadline() {
        val now = Instant.parse("2026-10-25T22:30:00Z") // 23:30 on October 25th (CET)

        assertEquals(status(1, false), dayOnly(2026, 10, 26).status(now, madrid))
    }

    // Time zones with unusual offsets

    @Test
    fun indiaHalfHourOffsetSwitchesDayAtItsLocalMidnight() {
        val kolkata = TimeZone.of("Asia/Kolkata") // UTC+5:30
        val deadline = dayOnly(2026, 11, 30)

        assertEquals(status(0, false), deadline.status(Instant.parse("2026-11-30T18:29:00Z"), kolkata))
        assertEquals(status(-1, true), deadline.status(Instant.parse("2026-11-30T18:30:00Z"), kolkata))
    }

    @Test
    fun nepalQuarterHourOffsetSwitchesDayAtItsLocalMidnight() {
        val kathmandu = TimeZone.of("Asia/Kathmandu") // UTC+5:45
        val deadline = dayOnly(2026, 11, 30)

        assertEquals(status(0, false), deadline.status(Instant.parse("2026-11-30T18:14:00Z"), kathmandu))
        assertEquals(status(-1, true), deadline.status(Instant.parse("2026-11-30T18:15:00Z"), kathmandu))
    }

    @Test
    fun theFurthestEastOffsetIsAlreadyOnTheNextDay() {
        val utcPlus14 = UtcOffset(hours = 14).asTimeZone()
        val now = Instant.parse("2026-11-30T10:00:00Z") // 00:00 on December 1st at UTC+14

        assertEquals(status(0, false), dayOnly(2026, 12, 1).status(now, utcPlus14))
        assertEquals(status(-1, true), dayOnly(2026, 11, 30).status(now, utcPlus14))
    }

    @Test
    fun theFurthestWestOffsetIsStillOnThePreviousDay() {
        val utcMinus12 = UtcOffset(hours = -12).asTimeZone()
        val now = Instant.parse("2026-11-30T10:00:00Z") // 22:00 on November 29th at UTC-12

        assertEquals(status(0, false), dayOnly(2026, 11, 29).status(now, utcMinus12))
        assertEquals(status(1, false), dayOnly(2026, 11, 30).status(now, utcMinus12))
    }

    // Supported range: years 2000 to 2100

    @Test
    fun firstDayOfTheSupportedRangeWorks() {
        val now = Instant.parse("2000-01-01T12:00:00Z")

        assertEquals(status(0, false), dayOnly(2000, 1, 1).status(now, madrid))
        assertEquals(status(1, false), dayOnly(2000, 1, 2).status(now, madrid))
    }

    @Test
    fun lastDayOfTheSupportedRangeWorks() {
        val now = Instant.parse("2100-12-31T12:00:00Z")

        assertEquals(status(0, false), dayOnly(2100, 12, 31).status(now, madrid))
        assertEquals(status(-1, true), dayOnly(2100, 12, 30).status(now, madrid))
    }

    @Test
    fun theWholeSupportedRangeIsCountedInCalendarDays() {
        val now = Instant.parse("2000-01-01T12:00:00Z")

        assertEquals(status(36889, false), dayOnly(2100, 12, 31).status(now, madrid))
    }
}
