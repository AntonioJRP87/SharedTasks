package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.date.status
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** The changed task and the activity lines to write with it (none if nothing changed). */
data class TaskUpdate(
    val task: Task,
    val activity: List<ActivityEntry>,
)

object PostponeTask {

    /** Gives the task a new deadline and marks it as postponed, noting the date change in its activity. */
    operator fun invoke(
        task: Task,
        newDeadline: Deadline,
        by: PersonId,
        activityId: String,
        now: Instant,
        zone: TimeZone,
    ): DomainResult<TaskUpdate> {
        if (task.deletedAt != null) return DomainResult.Failure(DomainError.NotFound)
        val check = TaskValidator.validateDeadlineEdit(task.deadline, newDeadline, now, zone)
        if (check is DomainResult.Failure) return check
        if (newDeadline == task.deadline) return DomainResult.Success(TaskUpdate(task, emptyList()))

        val postponed = task.copy(deadline = newDeadline, status = TaskStatus.POSTPONED)
        val activity = ActivityPolicy.entriesForEdit(task, postponed, by, now) { activityId }
        return DomainResult.Success(TaskUpdate(postponed, activity))
    }
}

/** A postponed task is pending again once the day of its new deadline arrives, as seen from [zone]. */
fun Task.effectiveStatus(now: Instant, zone: TimeZone): TaskStatus =
    if (status == TaskStatus.POSTPONED && deadline.status(now, zone).daysRemaining <= 0) TaskStatus.PENDING else status
