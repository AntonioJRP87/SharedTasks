package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import kotlin.time.Instant

/** What changes of a task are written in its activity, and how the activity is shown. */
object ActivityPolicy {

    /**
     * The lines to write when [old] becomes [new]: a date change and a responsible change are noted,
     * a title change is not. [idFor] gives the id of the line of each kind, so this stays free of randomness.
     */
    fun entriesForEdit(
        old: Task,
        new: Task,
        by: PersonId,
        now: Instant,
        idFor: (ActivityKind) -> String,
    ): List<ActivityEntry> = buildList {
        if (new.deadline != old.deadline) {
            add(ActivityEntry(idFor(ActivityKind.DATE_CHANGED), ActivityKind.DATE_CHANGED, by, now, new.deadline.asDetail()))
        }
        if (new.responsible != old.responsible) {
            add(ActivityEntry(idFor(ActivityKind.REASSIGNED), ActivityKind.REASSIGNED, by, now, new.responsible.asDetail()))
        }
    }

    /** Oldest first; lines at the same instant are ordered by id so the order is the same everywhere. */
    fun chronological(entries: List<ActivityEntry>): List<ActivityEntry> =
        entries.sortedWith(compareBy<ActivityEntry> { it.at }.thenBy { it.id })
}

internal fun Deadline.asDetail(): String = when (this) {
    is Deadline.DayOnly -> date.toString()
    is Deadline.DayAndTime -> instant.toString()
}

internal fun Responsible.asDetail(): String = when (this) {
    is Responsible.Person -> id.value
    Responsible.Both -> "BOTH"
}
