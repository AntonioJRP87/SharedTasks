package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus

/** The history of done tasks. */
object TaskHistory {

    /** Done tasks that are not deleted, from the most recent to the oldest. */
    fun of(tasks: List<Task>): List<Task> = tasks
        .filter { it.status == TaskStatus.DONE && it.done != null && it.deletedAt == null }
        .sortedWith(compareByDescending<Task> { it.done?.at }.thenBy { it.id })
}
