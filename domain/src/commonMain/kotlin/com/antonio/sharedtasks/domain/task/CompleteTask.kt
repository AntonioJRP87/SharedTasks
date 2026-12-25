package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.DoneInfo
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** What marking a task as done changes: the task itself, one activity line and, if it repeats, the next task. */
data class CompletionResult(
    val completed: Task,
    val activity: ActivityEntry,
    val next: Task?,
)

/**
 * Marks a task as done by [by] at [now].
 *
 * The next task of a repeating task gets a deterministic id ([nextTaskId]) and only fields that do not depend on
 * who completes it, so two people completing the same task at once produce the same next task.
 * If the next period is out of the supported range there is no next task, but the task is still completed.
 * [activityId] is supplied by the caller so that this function stays free of randomness.
 */
object CompleteTask {
    operator fun invoke(
        task: Task,
        by: PersonId,
        activityId: String,
        now: Instant,
        zone: TimeZone,
    ): DomainResult<CompletionResult> {
        if (task.deletedAt != null) return DomainResult.Failure(DomainError.NotFound)

        val completed = task.copy(status = TaskStatus.DONE, done = DoneInfo(by = by, at = now))
        val activity = ActivityEntry(id = activityId, kind = ActivityKind.DONE, by = by, at = now)
        val next = if (task.repeat == Repeat.NONE) null else nextTask(task, now, zone)
        return DomainResult.Success(CompletionResult(completed, activity, next))
    }

    private fun nextTask(task: Task, now: Instant, zone: TimeZone): Task? {
        val deadline = (nextPeriod(task.deadline, task.repeat, zone) as? DomainResult.Success)?.value ?: return null
        return Task(
            id = nextTaskId(task.id),
            title = task.title,
            deadline = deadline,
            responsible = task.responsible,
            repeat = task.repeat,
            status = TaskStatus.PENDING,
            createdBy = task.createdBy,
            createdAt = now,
        )
    }
}

private const val SERIES_SEPARATOR = "__"

/**
 * The id of the first task of the series that [id] belongs to: `abc__2` -> `abc`, `abc` -> `abc`.
 * Only a counter of digits after the last `__` counts as part of a series. The server uses the same rule.
 */
fun seriesRoot(id: String): String {
    val cut = id.lastIndexOf(SERIES_SEPARATOR)
    val counter = if (cut >= 0) id.substring(cut + SERIES_SEPARATOR.length) else ""
    return if (counter.isNotEmpty() && counter.all { it in '0'..'9' }) id.substring(0, cut) else id
}

/**
 * [id] with [tag] put inside its root, so a whole series moves together: `abc__2` -> `abc-tag__2`, `abc` -> `abc-tag`.
 * It is how a task keeps its place when another one already has its id (see `LinkPolicy`).
 */
fun taggedTaskId(id: String, tag: String): String {
    val root = seriesRoot(id)
    return root + "-" + tag + id.substring(root.length)
}

/**
 * The id of the task that follows [id] in a repeating series: `abc` -> `abc__1` -> `abc__2`...
 * It counts up from the root id so ids never grow, and it is the same on every device.
 */
fun nextTaskId(id: String): String {
    val cut = id.lastIndexOf(SERIES_SEPARATOR)
    val counter = if (cut >= 0) id.substring(cut + SERIES_SEPARATOR.length).toIntOrNull() else null
    return if (cut >= 0 && counter != null) {
        id.substring(0, cut) + SERIES_SEPARATOR + (counter + 1)
    } else {
        id + SERIES_SEPARATOR + 1
    }
}
