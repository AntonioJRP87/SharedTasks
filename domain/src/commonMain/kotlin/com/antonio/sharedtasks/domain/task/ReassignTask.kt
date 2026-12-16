package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlin.time.Instant

object ReassignTask {

    /** Gives the task a new responsible, noting it in its activity. Status and deadline do not change. */
    operator fun invoke(
        task: Task,
        newResponsible: Responsible,
        household: Household,
        by: PersonId,
        activityId: String,
        now: Instant,
    ): DomainResult<TaskUpdate> {
        if (task.deletedAt != null) return DomainResult.Failure(DomainError.NotFound)
        val check = ResponsiblePolicy.validate(newResponsible, household)
        if (check is DomainResult.Failure) return check

        val reassigned = task.copy(responsible = newResponsible)
        val activity = ActivityPolicy.entriesForEdit(task, reassigned, by, now) { activityId }
        return DomainResult.Success(TaskUpdate(reassigned, activity))
    }
}
