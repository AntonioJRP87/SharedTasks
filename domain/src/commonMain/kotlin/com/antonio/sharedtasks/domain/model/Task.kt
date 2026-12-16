package com.antonio.sharedtasks.domain.model

import kotlin.time.Instant

/** Who is in charge of a task: one person or both. */
sealed interface Responsible {
    data class Person(val id: PersonId) : Responsible
    data object Both : Responsible
}

enum class Repeat { NONE, MONTHLY, YEARLY }

/** Overdue is not stored: it is derived from the deadline (see [Deadline]). */
enum class TaskStatus { PENDING, POSTPONED, DONE }

data class DoneInfo(val by: PersonId, val at: Instant)

data class Task(
    val id: String,
    val title: String,
    val deadline: Deadline,
    val responsible: Responsible,
    val repeat: Repeat,
    val status: TaskStatus,
    val createdBy: PersonId,
    val createdAt: Instant,
    val done: DoneInfo? = null,
    val deletedAt: Instant? = null,
)

enum class ActivityKind { CREATED, REASSIGNED, DATE_CHANGED, DONE, NOTICE_SENT }

/** One line of the timeline of a task. [detail] holds the new responsible, the new date or the notice type. */
data class ActivityEntry(
    val id: String,
    val kind: ActivityKind,
    val by: PersonId?,
    val at: Instant,
    val detail: String? = null,
)
