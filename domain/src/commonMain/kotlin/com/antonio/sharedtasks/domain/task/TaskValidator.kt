package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Rules for the text and the dates of tasks and profiles.
 *
 * "Today" is always the calendar day of `now` in `zone`, both passed in by the caller.
 * Lengths count UTF-16 units, the same as `String.length`.
 */
object TaskValidator {
    const val MAX_TITLE_LENGTH = 100
    const val MAX_NAME_LENGTH = 40

    private val firstSupportedDay = LocalDate(2000, 1, 1)
    private val lastSupportedDay = LocalDate(2100, 12, 31)

    fun validateTitle(title: String): DomainResult<Unit> = when {
        title.isBlank() -> fail(DomainError.TitleBlank)
        title.length > MAX_TITLE_LENGTH -> fail(DomainError.TitleTooLong)
        else -> ok()
    }

    /** A missing or empty name is valid: it is kept as it is. */
    fun validateName(name: String?): DomainResult<Unit> =
        if (name != null && name.length > MAX_NAME_LENGTH) fail(DomainError.NameTooLong) else ok()

    /** The deadline must fall between 2000-01-01 and 2100-12-31 as seen from [zone]. */
    fun validateRange(deadline: Deadline, zone: TimeZone): DomainResult<Unit> {
        val day = deadline.calendarDay(zone)
        return if (day < firstSupportedDay || day > lastSupportedDay) fail(DomainError.DeadlineOutOfRange) else ok()
    }

    /** For a new task or a changed date: in range and not before today. */
    fun validateNewDeadline(deadline: Deadline, now: Instant, zone: TimeZone): DomainResult<Unit> {
        val range = validateRange(deadline, zone)
        if (range is DomainResult.Failure) return range
        val today = now.toLocalDateTime(zone).date
        val inThePast = when (deadline) {
            is Deadline.DayOnly -> deadline.date < today
            // An exact instant that has been reached is already overdue.
            is Deadline.DayAndTime -> deadline.instant <= now
        }
        return if (inThePast) fail(DomainError.DeadlineInPast) else ok()
    }

    /** When editing, only a deadline that actually changes is checked, so an overdue task can still be edited. */
    fun validateDeadlineEdit(previous: Deadline, new: Deadline, now: Instant, zone: TimeZone): DomainResult<Unit> =
        if (new == previous) ok() else validateNewDeadline(new, now, zone)

    private fun Deadline.calendarDay(zone: TimeZone): LocalDate = when (this) {
        is Deadline.DayOnly -> date
        is Deadline.DayAndTime -> instant.toLocalDateTime(zone).date
    }

    private fun ok() = DomainResult.Success(Unit)
    private fun fail(error: DomainError) = DomainResult.Failure(error)
}
