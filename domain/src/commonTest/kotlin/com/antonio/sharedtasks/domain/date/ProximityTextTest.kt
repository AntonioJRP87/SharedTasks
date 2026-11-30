package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DeadlineStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ProximityTextTest {

    private fun text(daysRemaining: Int, isOverdue: Boolean) =
        DeadlineStatus(daysRemaining, isOverdue).proximityText()

    @Test
    fun twoOrMoreDaysAheadSaysDueInNDays() {
        assertEquals("vence en 2 días", text(2, false))
        assertEquals("vence en 30 días", text(30, false))
    }

    @Test
    fun aVeryLargeNumberOfDaysAheadIsNotCapped() {
        assertEquals("vence en 36889 días", text(36889, false))
    }

    @Test
    fun oneDayAheadSaysDueTomorrow() {
        assertEquals("vence mañana", text(1, false))
    }

    @Test
    fun dueTodayAndNotOverdueSaysDueToday() {
        assertEquals("vence hoy", text(0, false))
    }

    @Test
    fun dueTodayAndOverdueSaysOverdueToday() {
        assertEquals("vencida hoy", text(0, true))
    }

    @Test
    fun oneDayOverdueSaysOverdueYesterday() {
        assertEquals("vencida ayer", text(-1, true))
    }

    @Test
    fun twoOrMoreDaysOverdueSaysOverdueNDaysAgo() {
        assertEquals("vencida hace 2 días", text(-2, true))
        assertEquals("vencida hace 30 días", text(-30, true))
    }

    @Test
    fun aVeryLargeNumberOfDaysOverdueIsNotCapped() {
        assertEquals("vencida hace 36889 días", text(-36889, true))
    }

    @Test
    fun aDeadlineWithTimeDueInHoursStillSaysDueTodayWithoutHours() {
        val now = Instant.parse("2026-11-30T08:00:00Z")
        val deadline = Deadline.DayAndTime(Instant.parse("2026-11-30T10:00:00Z")) // two hours ahead

        assertEquals("vence hoy", deadline.status(now, TimeZone.UTC).proximityText())
    }

    @Test
    fun aDeadlineWithTimePassedByHoursSaysOverdueTodayWithoutHours() {
        val now = Instant.parse("2026-11-30T10:00:00Z")
        val deadline = Deadline.DayAndTime(Instant.parse("2026-11-30T08:00:00Z")) // two hours ago

        assertEquals("vencida hoy", deadline.status(now, TimeZone.UTC).proximityText())
    }

    @Test
    fun aDayOnlyDeadlineGoesFromDueTomorrowToOverdueYesterdayAsDaysPass() {
        val deadline = Deadline.DayOnly(LocalDate(2026, 12, 1))

        assertEquals("vence mañana", deadline.status(Instant.parse("2026-11-30T10:00:00Z"), TimeZone.UTC).proximityText())
        assertEquals("vence hoy", deadline.status(Instant.parse("2026-12-01T10:00:00Z"), TimeZone.UTC).proximityText())
        assertEquals("vencida ayer", deadline.status(Instant.parse("2026-12-02T10:00:00Z"), TimeZone.UTC).proximityText())
    }
}
