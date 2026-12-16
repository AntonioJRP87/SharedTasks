package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** How long "Undo" is offered after a change. The design asks for at least 10 seconds. */
val UNDO_WINDOW: Duration = 10.seconds

object DeleteTask {

    /**
     * Marks the task as deleted at [now]. It is kept only for the [UNDO_WINDOW] and then purged.
     * A repeating task does not create its next period when deleted.
     */
    operator fun invoke(task: Task, now: Instant): DomainResult<Task> =
        if (task.deletedAt != null) {
            DomainResult.Failure(DomainError.NotFound)
        } else {
            DomainResult.Success(task.copy(deletedAt = now))
        }
}

object TaskList {

    /** The tasks to show: deleted ones are hidden from both people at once. */
    fun visible(tasks: List<Task>): List<Task> = tasks.filter { it.deletedAt == null }
}

/** True once the undo window of a deleted task has passed, so it can be removed for good. */
fun Task.canBePurged(now: Instant): Boolean {
    val deletedAt = deletedAt ?: return false
    return now > deletedAt + UNDO_WINDOW
}
