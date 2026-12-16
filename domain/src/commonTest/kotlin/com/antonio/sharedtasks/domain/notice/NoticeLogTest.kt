package com.antonio.sharedtasks.domain.notice

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.NoticeKind
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.PersonId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class NoticeLogTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val at = Instant.parse("2026-12-16T10:00:00Z")
    private val key = "2027-01-10"

    private fun sent(person: PersonId, kind: NoticeKind, dueKey: String = key) = NoticeRecord("t1", person, kind, dueKey, at)

    // Which notices were already sent (FR-27)

    @Test
    fun aNoticeSentToAPersonForADeadlineIsRemembered() {
        val log = listOf(sent(ana, NoticeKind.Days7))

        assertTrue(NoticeLog.hasBeenSent(log, ana, NoticeKind.Days7, key))
    }

    @Test
    fun aNoticeIsRememberedPerPersonKindAndDeadline() {
        val log = listOf(sent(ana, NoticeKind.Days7))

        assertFalse(NoticeLog.hasBeenSent(log, ben, NoticeKind.Days7, key))
        assertFalse(NoticeLog.hasBeenSent(log, ana, NoticeKind.Days30, key))
        assertFalse(NoticeLog.hasBeenSent(log, ana, NoticeKind.DueDay, key))
    }

    // A new deadline allows an equivalent notice again (FR-28)

    @Test
    fun afterTheDeadlineChangesAnEquivalentNoticeCanBeSentAgain() {
        val log = listOf(sent(ana, NoticeKind.Days7, dueKey = "2027-01-10"))

        val newKey = NoticeLog.dueKey(Deadline.DayOnly(LocalDate(2027, 2, 10)))

        assertFalse(NoticeLog.hasBeenSent(log, ana, NoticeKind.Days7, newKey))
    }

    @Test
    fun theDeadlineKeyIsTheDayForADayOnlyDeadlineAndTheInstantForADayAndTimeOne() {
        assertEquals("2027-01-10", NoticeLog.dueKey(Deadline.DayOnly(LocalDate(2027, 1, 10))))
        assertEquals("2027-01-10T08:00:00Z", NoticeLog.dueKey(Deadline.DayAndTime(Instant.parse("2027-01-10T08:00:00Z"))))
        assertNotEquals(
            NoticeLog.dueKey(Deadline.DayOnly(LocalDate(2027, 1, 10))),
            NoticeLog.dueKey(Deadline.DayOnly(LocalDate(2027, 1, 11))),
        )
    }

    // Escalation: at most 3 days (FR-29)

    @Test
    fun escalationStartsAtDayOneWhenNothingWasSent() {
        assertEquals(1, NoticeLog.nextEscalationDay(emptyList(), ana, key))
    }

    @Test
    fun escalationContinuesWithTheNextDayAfterTheOnesAlreadySent() {
        val log = listOf(sent(ana, NoticeKind.Escalation(1)))

        assertEquals(2, NoticeLog.nextEscalationDay(log, ana, key))
        assertEquals(3, NoticeLog.nextEscalationDay(log + sent(ana, NoticeKind.Escalation(2)), ana, key))
    }

    @Test
    fun noMoreThanThreeEscalationNoticesAreSent() {
        val log = (1..3).map { sent(ana, NoticeKind.Escalation(it)) }

        assertEquals(3, NoticeLog.escalationDaysSent(log, ana, key))
        assertNull(NoticeLog.nextEscalationDay(log, ana, key))
    }

    @Test
    fun escalationOfAnotherPersonOrAnotherDeadlineDoesNotCount() {
        val log = (1..3).map { sent(ben, NoticeKind.Escalation(it)) } + sent(ana, NoticeKind.Escalation(1), dueKey = "2026-12-01")

        assertEquals(1, NoticeLog.nextEscalationDay(log, ana, key))
    }

    // Partner reminder: one per task and day (FR-30)

    @Test
    fun aSecondReminderFromThePartnerTheSameDayIsDetected() {
        val today = LocalDate(2026, 12, 16)
        val log = listOf(sent(ben, NoticeKind.PartnerReminder(today)))

        assertTrue(NoticeLog.partnerReminderSentOn(log, today))
    }

    @Test
    fun aReminderOfAnotherDayDoesNotBlockTodaysOne() {
        val log = listOf(sent(ben, NoticeKind.PartnerReminder(LocalDate(2026, 12, 15))))

        assertFalse(NoticeLog.partnerReminderSentOn(log, LocalDate(2026, 12, 16)))
    }

    @Test
    fun otherKindsOfNoticeDoNotCountAsAPartnerReminder() {
        val log = listOf(sent(ben, NoticeKind.DueDay))

        assertFalse(NoticeLog.partnerReminderSentOn(log, LocalDate(2026, 12, 16)))
    }
}
