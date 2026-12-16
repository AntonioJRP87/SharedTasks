package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class NextPeriodTest {

    private val madrid = TimeZone.of("Europe/Madrid")

    private fun day(y: Int, m: Int, d: Int) = Deadline.DayOnly(LocalDate(y, m, d))
    private fun instant(iso: String) = Deadline.DayAndTime(Instant.parse(iso))
    private fun success(deadline: Deadline) = DomainResult.Success(deadline)

    @Test
    fun monthlyMovesToTheSameDayOfTheNextMonth() {
        assertEquals(success(day(2027, 2, 15)), nextPeriod(day(2027, 1, 15), Repeat.MONTHLY, madrid))
    }

    @Test
    fun monthlyFromTheThirtyFirstOfJanuaryGoesToTheLastDayOfFebruary() {
        assertEquals(success(day(2027, 2, 28)), nextPeriod(day(2027, 1, 31), Repeat.MONTHLY, madrid))
    }

    @Test
    fun monthlyFromTheThirtyFirstOfJanuaryGoesToTheTwentyNinthInALeapYear() {
        assertEquals(success(day(2028, 2, 29)), nextPeriod(day(2028, 1, 31), Repeat.MONTHLY, madrid))
    }

    @Test
    fun monthlyAcrossTheEndOfTheYearGoesToJanuary() {
        assertEquals(success(day(2027, 1, 20)), nextPeriod(day(2026, 12, 20), Repeat.MONTHLY, madrid))
    }

    @Test
    fun yearlyMovesToTheSameDayOfTheNextYear() {
        assertEquals(success(day(2027, 3, 10)), nextPeriod(day(2026, 3, 10), Repeat.YEARLY, madrid))
    }

    @Test
    fun yearlyFromTheTwentyNinthOfFebruaryGoesToTheTwentyEighth() {
        assertEquals(success(day(2029, 2, 28)), nextPeriod(day(2028, 2, 29), Repeat.YEARLY, madrid))
    }

    @Test
    fun monthlyIsCalculatedFromThePreviousDeadlineSoItDoesNotCatchUpWithToday() {
        // A deadline long past still gives the following period of that deadline, even if that is also past.
        assertEquals(success(day(2026, 2, 28)), nextPeriod(day(2026, 1, 31), Repeat.MONTHLY, madrid))
    }

    @Test
    fun chainedMonthsKeepStartingFromThePreviousDeadline() {
        val second = (nextPeriod(day(2027, 1, 31), Repeat.MONTHLY, madrid) as DomainResult.Success).value
        assertEquals(success(day(2027, 3, 28)), nextPeriod(second, Repeat.MONTHLY, madrid))
    }

    @Test
    fun dayAndTimeKeepsTheSameLocalHourAcrossAClockChange() {
        // 09:00 in Madrid (CET, UTC+1) on 15 Mar 2027; the clocks go forward on 28 Mar, so 15 Apr 09:00 is CEST (UTC+2).
        val next = nextPeriod(instant("2027-03-15T08:00:00Z"), Repeat.MONTHLY, madrid)

        assertEquals(success(instant("2027-04-15T07:00:00Z")), next)
    }

    @Test
    fun yearlyDayAndTimeKeepsTheLocalHourAcrossAClockChange() {
        // 09:00 CEST on 15 Jul 2026 -> 09:00 CEST on 15 Jul 2027 is the same offset; 09:00 CET on 15 Jan stays CET.
        assertEquals(success(instant("2027-01-15T08:00:00Z")), nextPeriod(instant("2026-01-15T08:00:00Z"), Repeat.YEARLY, madrid))
        assertEquals(success(instant("2027-07-15T07:00:00Z")), nextPeriod(instant("2026-07-15T07:00:00Z"), Repeat.YEARLY, madrid))
    }

    @Test
    fun dayAndTimeUsesTheGivenZoneToFindTheLocalDay() {
        // 23:30Z on 31 Jan is already 1 Feb in Madrid, so the next month is 1 Mar, 00:30 local = 23:30Z on 28 Feb.
        val next = nextPeriod(instant("2027-01-31T23:30:00Z"), Repeat.MONTHLY, madrid)

        assertEquals(success(instant("2027-02-28T23:30:00Z")), next)
    }

    @Test
    fun aNextPeriodAfterTheLastSupportedDayIsOutOfRange() {
        assertEquals(failure(), nextPeriod(day(2100, 12, 31), Repeat.YEARLY, madrid))
        assertEquals(failure(), nextPeriod(day(2100, 12, 15), Repeat.MONTHLY, madrid))
    }

    @Test
    fun aTaskThatDoesNotRepeatHasNoNextPeriod() {
        assertFailsWith<IllegalArgumentException> { nextPeriod(day(2027, 1, 15), Repeat.NONE, madrid) }
    }

    private fun failure() = DomainResult.Failure(DomainError.DeadlineOutOfRange)
}
