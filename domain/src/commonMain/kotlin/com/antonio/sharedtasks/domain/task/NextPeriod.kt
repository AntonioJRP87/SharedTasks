package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * The deadline of the next period of a repeating task, counted from the previous deadline
 * (never from the day the task was marked as done).
 *
 * When the day does not exist in the target month the last day of that month is used
 * (31 Jan + 1 month = 28 or 29 Feb). A *day and time* deadline keeps its local hour in [zone].
 * Fails with `DeadlineOutOfRange` if the result leaves the supported range.
 *
 * @throws IllegalArgumentException if [repeat] is [Repeat.NONE]: a task that does not repeat has no next period.
 */
fun nextPeriod(deadline: Deadline, repeat: Repeat, zone: TimeZone): DomainResult<Deadline> {
    require(repeat != Repeat.NONE) { "A task that does not repeat has no next period" }
    val next = when (deadline) {
        is Deadline.DayOnly -> Deadline.DayOnly(deadline.date.plusPeriod(repeat))

        is Deadline.DayAndTime -> {
            val local = deadline.instant.toLocalDateTime(zone)
            val date = local.date.plusPeriod(repeat)
            Deadline.DayAndTime(LocalDateTime(date, local.time).toInstant(zone))
        }
    }
    val range = TaskValidator.validateRange(next, zone)
    return if (range is DomainResult.Failure) range else DomainResult.Success(next)
}

private fun LocalDate.plusPeriod(repeat: Repeat): LocalDate = when (repeat) {
    Repeat.MONTHLY -> plus(1, DateTimeUnit.MONTH)
    Repeat.YEARLY -> plus(1, DateTimeUnit.YEAR)
    Repeat.NONE -> error("A task that does not repeat has no next period")
}
