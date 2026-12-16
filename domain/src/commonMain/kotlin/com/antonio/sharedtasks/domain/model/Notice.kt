package com.antonio.sharedtasks.domain.model

import kotlinx.datetime.LocalDate
import kotlin.time.Instant

sealed interface NoticeKind {
    data object Days30 : NoticeKind
    data object Days7 : NoticeKind
    data object DueDay : NoticeKind

    /** One per day after the deadline passes, [day] from 1 to 3. */
    data class Escalation(val day: Int) : NoticeKind {
        init {
            require(day in 1..MAX_ESCALATION_DAYS) { "Escalation goes from day 1 to $MAX_ESCALATION_DAYS" }
        }
    }

    /** A reminder one person sends to the other; [localDay] is the sender's day, so there is one per day. */
    data class PartnerReminder(val localDay: LocalDate) : NoticeKind

    companion object {
        const val MAX_ESCALATION_DAYS = 3
    }
}

/** A notice already sent to [person] for [taskId]; [dueKey] identifies the deadline it was sent for. */
data class NoticeRecord(
    val taskId: String,
    val person: PersonId,
    val kind: NoticeKind,
    val dueKey: String,
    val sentAt: Instant,
)
