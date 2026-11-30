package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DeadlineStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DeadlineStatusTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val canary = TimeZone.of("Atlantic/Canary")
    private fun dayOnly(year: Int, month: Int, day: Int) = Deadline.DayOnly(LocalDate(year, month, day))
    private fun dayAndTime(isoInstant: String) = Deadline.DayAndTime(Instant.parse(isoInstant))

    @Test
    fun dayOnlyDueTodayHasZeroDaysAndIsNotOverdue() {
        val now = Instant.parse("2026-11-30T10:00:00Z") // 11:00 in Madrid

        assertEquals(DeadlineStatus(daysRemaining = 0, isOverdue = false), dayOnly(2026, 11, 30).status(now, madrid))
    }

    @Test
    fun dayOnlyDueTodayIsNotOverdueUntilTheEndOfTheDay() {
        val now = Instant.parse("2026-11-30T22:59:59Z") // 23:59:59 in Madrid

        assertEquals(DeadlineStatus(daysRemaining = 0, isOverdue = false), dayOnly(2026, 11, 30).status(now, madrid))
    }

    @Test
    fun dayOnlyInTheFutureHasPositiveDaysAndIsNotOverdue() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        assertEquals(DeadlineStatus(daysRemaining = 5, isOverdue = false), dayOnly(2026, 12, 5).status(now, madrid))
    }

    @Test
    fun dayOnlyInThePastHasNegativeDaysAndIsOverdue() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        assertEquals(DeadlineStatus(daysRemaining = -3, isOverdue = true), dayOnly(2026, 11, 27).status(now, madrid))
    }

    @Test
    fun dayOnlyBecomesOverdueAtLocalMidnight() {
        val now = Instant.parse("2026-11-30T23:00:00Z") // 00:00 on December 1st in Madrid

        assertEquals(DeadlineStatus(daysRemaining = -1, isOverdue = true), dayOnly(2026, 11, 30).status(now, madrid))
    }

    @Test
    fun dayOnlyDaysAreCountedInTheGivenTimeZone() {
        val now = Instant.parse("2026-11-30T23:30:00Z") // December 1st in Madrid, November 30th in UTC
        val deadline = dayOnly(2026, 12, 1)

        assertEquals(DeadlineStatus(daysRemaining = 0, isOverdue = false), deadline.status(now, madrid))
        assertEquals(DeadlineStatus(daysRemaining = 1, isOverdue = false), deadline.status(now, TimeZone.UTC))
    }

    @Test
    fun sameInputsGiveTheSameResult() {
        val now = Instant.parse("2026-11-30T10:00:00Z")
        val deadline = dayOnly(2026, 12, 15)

        assertEquals(deadline.status(now, madrid), deadline.status(now, madrid))
    }

    @Test
    fun dayAndTimeEarlierTheSameDayIsNotOverdue() {
        val now = Instant.parse("2026-11-30T06:00:00Z") // 07:00 in Madrid

        assertEquals(DeadlineStatus(0, isOverdue = false), dayAndTime("2026-11-30T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeOneSecondBeforeItsInstantIsNotOverdue() {
        val now = Instant.parse("2026-11-30T08:59:59Z")

        assertEquals(DeadlineStatus(0, isOverdue = false), dayAndTime("2026-11-30T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeAtItsExactInstantIsOverdue() {
        val now = Instant.parse("2026-11-30T09:00:00Z")

        assertEquals(DeadlineStatus(0, isOverdue = true), dayAndTime("2026-11-30T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeAfterItsInstantTheSameDayIsOverdueWithZeroDays() {
        val now = Instant.parse("2026-11-30T15:00:00Z")

        assertEquals(DeadlineStatus(0, isOverdue = true), dayAndTime("2026-11-30T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeOnAFutureDayHasPositiveDays() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        assertEquals(DeadlineStatus(5, isOverdue = false), dayAndTime("2026-12-05T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeFromPreviousDaysIsOverdueWithNegativeDays() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        assertEquals(DeadlineStatus(-3, isOverdue = true), dayAndTime("2026-11-27T09:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeAtMidnightBelongsToTheNewDay() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        // 00:00 on December 1st in Madrid
        assertEquals(DeadlineStatus(1, isOverdue = false), dayAndTime("2026-11-30T23:00:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeAtOneMinuteToMidnightBelongsToTheEndingDay() {
        val now = Instant.parse("2026-11-30T10:00:00Z")

        // 23:59 on November 30th in Madrid
        assertEquals(DeadlineStatus(0, isOverdue = false), dayAndTime("2026-11-30T22:59:00Z").status(now, madrid))
    }

    @Test
    fun dayAndTimeHasADifferentDueDayInEachTimeZone() {
        val now = Instant.parse("2026-11-30T12:00:00Z")
        val deadline = dayAndTime("2026-11-30T23:30:00Z") // 00:30 on December 1st in Madrid, 23:30 on November 30th in Canary

        assertEquals(DeadlineStatus(1, isOverdue = false), deadline.status(now, madrid))
        assertEquals(DeadlineStatus(0, isOverdue = false), deadline.status(now, canary))
    }

    @Test
    fun dayAndTimeSameInputsGiveTheSameResult() {
        val now = Instant.parse("2026-11-30T10:00:00Z")
        val deadline = dayAndTime("2026-12-15T09:00:00Z")

        assertEquals(deadline.status(now, madrid), deadline.status(now, madrid))
    }

    @Test
    fun overdueAlwaysMatchesTheSignOfTheDaysRemaining() {
        val zones = listOf(madrid, canary, TimeZone.UTC, TimeZone.of("Asia/Kolkata"), TimeZone.of("Asia/Kathmandu"))
        val dayOnlyDeadlines = listOf(dayOnly(2026, 11, 29), dayOnly(2026, 11, 30), dayOnly(2026, 12, 1))
        val timedDeadlines = listOf(
            dayAndTime("2026-11-29T23:30:00Z"),
            dayAndTime("2026-11-30T09:00:00Z"),
            dayAndTime("2026-11-30T23:00:00Z"),
        )
        val start = Instant.parse("2026-11-29T00:00:00Z")

        for (zone in zones) {
            for (step in 0..(4 * 24 * 4)) { // every 15 minutes during four days
                val now = start + (step * 15).minutes
                for (deadline in dayOnlyDeadlines + timedDeadlines) {
                    val status = deadline.status(now, zone)
                    val context = "$deadline at $now in $zone -> $status"
                    if (status.daysRemaining > 0) assertFalse(status.isOverdue, context)
                    if (status.daysRemaining < 0) assertTrue(status.isOverdue, context)
                }
            }
        }
    }
}
