package com.antonio.sharedtasks.domain.notice

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.NoticeKind
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.PersonId
import kotlinx.datetime.LocalDate

/**
 * What the record of sent notices of one task says. The server that sends notices (KAN-60, KAN-61) follows
 * these rules so no notice is repeated, escalation stops after 3 days and a person is reminded once a day.
 */
object NoticeLog {

    /** Identifies the deadline a notice was sent for: a new deadline allows an equivalent notice again (FR-28). */
    fun dueKey(deadline: Deadline): String = when (deadline) {
        is Deadline.DayOnly -> deadline.date.toString()
        is Deadline.DayAndTime -> deadline.instant.toString()
    }

    /** True if [person] already got this kind of notice for this deadline (FR-27). */
    fun hasBeenSent(sent: List<NoticeRecord>, person: PersonId, kind: NoticeKind, dueKey: String): Boolean =
        sent.any { it.person == person && it.kind == kind && it.dueKey == dueKey }

    fun escalationDaysSent(sent: List<NoticeRecord>, person: PersonId, dueKey: String): Int =
        sent.count { it.person == person && it.dueKey == dueKey && it.kind is NoticeKind.Escalation }

    /** The escalation day to send next (1 to 3), or null once the 3 have been sent (FR-29). */
    fun nextEscalationDay(sent: List<NoticeRecord>, person: PersonId, dueKey: String): Int? {
        val next = escalationDaysSent(sent, person, dueKey) + 1
        return next.takeIf { it <= NoticeKind.MAX_ESCALATION_DAYS }
    }

    /** True if a reminder from the partner was already sent for this task on [localDay] (FR-30). */
    fun partnerReminderSentOn(sent: List<NoticeRecord>, localDay: LocalDate): Boolean =
        sent.any { (it.kind as? NoticeKind.PartnerReminder)?.localDay == localDay }
}
