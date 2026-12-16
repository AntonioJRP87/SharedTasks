package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TaskValidatorTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val now = Instant.parse("2026-12-16T10:00:00Z") // 11:00 on 16 Dec in Madrid
    private val ok = DomainResult.Success(Unit)

    private fun failure(error: DomainError) = DomainResult.Failure(error)
    private fun day(y: Int, m: Int, d: Int) = Deadline.DayOnly(LocalDate(y, m, d))
    private fun instant(iso: String) = Deadline.DayAndTime(Instant.parse(iso))

    // Title (FR-15, FR-15b)

    @Test
    fun emptyTitleIsRejected() {
        assertEquals(failure(DomainError.TitleBlank), TaskValidator.validateTitle(""))
    }

    @Test
    fun titleWithOnlySpacesIsRejected() {
        assertEquals(failure(DomainError.TitleBlank), TaskValidator.validateTitle("   "))
    }

    @Test
    fun titleOfOneHundredCharactersIsAccepted() {
        assertEquals(ok, TaskValidator.validateTitle("a".repeat(100)))
    }

    @Test
    fun titleOfOneHundredAndOneCharactersIsRejected() {
        assertEquals(failure(DomainError.TitleTooLong), TaskValidator.validateTitle("a".repeat(101)))
    }

    // Name (FR-3, FR-15b)

    @Test
    fun missingOrEmptyNameIsAccepted() {
        assertEquals(ok, TaskValidator.validateName(null))
        assertEquals(ok, TaskValidator.validateName(""))
    }

    @Test
    fun nameOfFortyCharactersIsAcceptedAndFortyOneIsRejected() {
        assertEquals(ok, TaskValidator.validateName("n".repeat(40)))
        assertEquals(failure(DomainError.NameTooLong), TaskValidator.validateName("n".repeat(41)))
    }

    // Range (FR-17)

    @Test
    fun theFirstAndLastSupportedDaysAreInRange() {
        assertEquals(ok, TaskValidator.validateRange(day(2000, 1, 1), madrid))
        assertEquals(ok, TaskValidator.validateRange(day(2100, 12, 31), madrid))
    }

    @Test
    fun daysOutsideTheSupportedRangeAreRejected() {
        assertEquals(failure(DomainError.DeadlineOutOfRange), TaskValidator.validateRange(day(1999, 12, 31), madrid))
        assertEquals(failure(DomainError.DeadlineOutOfRange), TaskValidator.validateRange(day(2101, 1, 1), madrid))
    }

    @Test
    fun anInstantOutsideTheRangeInTheGivenZoneIsRejected() {
        // 2100-12-31T23:30Z is already 2101-01-01 in Madrid.
        assertEquals(
            failure(DomainError.DeadlineOutOfRange),
            TaskValidator.validateRange(instant("2100-12-31T23:30:00Z"), madrid),
        )
        assertEquals(ok, TaskValidator.validateRange(instant("2100-12-31T22:30:00Z"), madrid))
    }

    // New deadline: not before today (FR-16)

    @Test
    fun dayOnlyTodayIsAccepted() {
        assertEquals(ok, TaskValidator.validateNewDeadline(day(2026, 12, 16), now, madrid))
    }

    @Test
    fun dayOnlyYesterdayIsRejected() {
        assertEquals(
            failure(DomainError.DeadlineInPast),
            TaskValidator.validateNewDeadline(day(2026, 12, 15), now, madrid),
        )
    }

    @Test
    fun todayIsCalculatedInTheDeviceZone() {
        // 23:30Z on 16 Dec is already 17 Dec in Madrid, so the 16th is the past there.
        val late = Instant.parse("2026-12-16T23:30:00Z")

        assertEquals(failure(DomainError.DeadlineInPast), TaskValidator.validateNewDeadline(day(2026, 12, 16), late, madrid))
        assertEquals(ok, TaskValidator.validateNewDeadline(day(2026, 12, 16), late, TimeZone.UTC))
    }

    @Test
    fun dayAndTimeInThePastIsRejected() {
        assertEquals(
            failure(DomainError.DeadlineInPast),
            TaskValidator.validateNewDeadline(instant("2026-12-16T09:59:59Z"), now, madrid),
        )
    }

    @Test
    fun dayAndTimeAtTheExactNowIsRejectedBecauseItIsAlreadyOverdue() {
        assertEquals(failure(DomainError.DeadlineInPast), TaskValidator.validateNewDeadline(instant("2026-12-16T10:00:00Z"), now, madrid))
    }

    @Test
    fun dayAndTimeLaterTodayIsAccepted() {
        assertEquals(ok, TaskValidator.validateNewDeadline(instant("2026-12-16T10:00:01Z"), now, madrid))
    }

    @Test
    fun newDeadlineOutOfRangeIsReportedAsOutOfRange() {
        assertEquals(failure(DomainError.DeadlineOutOfRange), TaskValidator.validateNewDeadline(day(2101, 1, 1), now, madrid))
    }

    // Editing: only a changed date is checked (FR-16)

    @Test
    fun editingWithTheSameOverdueDeadlineIsAccepted() {
        val overdue = day(2026, 12, 1)

        assertEquals(ok, TaskValidator.validateDeadlineEdit(previous = overdue, new = overdue, now = now, zone = madrid))
    }

    @Test
    fun changingTheDeadlineToThePastIsRejected() {
        assertEquals(
            failure(DomainError.DeadlineInPast),
            TaskValidator.validateDeadlineEdit(previous = day(2026, 12, 20), new = day(2026, 12, 1), now = now, zone = madrid),
        )
    }

    @Test
    fun changingTheDeadlineToTheFutureIsAccepted() {
        assertEquals(
            ok,
            TaskValidator.validateDeadlineEdit(previous = day(2026, 12, 1), new = day(2027, 1, 5), now = now, zone = madrid),
        )
    }
}
