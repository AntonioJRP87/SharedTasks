package com.antonio.sharedtasks.domain.model

import com.antonio.sharedtasks.domain.error.DomainError
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant

class ModelEntitiesTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")

    @Test
    fun profileWithoutNameKeepsItAbsent() {
        val profile = PersonProfile(id = ana, name = null, color = PersonColor.PURPLE)

        assertNull(profile.name)
    }

    @Test
    fun profileWithEmptyNameKeepsItEmpty() {
        val profile = PersonProfile(id = ana, name = "", color = PersonColor.TEAL)

        assertEquals("", profile.name)
    }

    @Test
    fun thereAreExactlyFourIdentifierColors() {
        assertEquals(
            listOf(PersonColor.PURPLE, PersonColor.TERRACOTTA, PersonColor.TEAL, PersonColor.GRAPHITE),
            PersonColor.entries,
        )
    }

    @Test
    fun overdueIsNotAStoredTaskStatus() {
        assertEquals(
            listOf(TaskStatus.PENDING, TaskStatus.POSTPONED, TaskStatus.DONE),
            TaskStatus.entries,
        )
    }

    @Test
    fun repeatCanBeNoneMonthlyOrYearly() {
        assertEquals(listOf(Repeat.NONE, Repeat.MONTHLY, Repeat.YEARLY), Repeat.entries)
    }

    @Test
    fun householdAcceptsOneOrTwoMembers() {
        assertEquals(listOf(ana), Household("h1", listOf(ana)).members)
        assertEquals(listOf(ana, ben), Household("h2", listOf(ana, ben)).members)
    }

    @Test
    fun householdRejectsNoMembers() {
        assertFailsWith<IllegalArgumentException> { Household("h", emptyList()) }
    }

    @Test
    fun householdRejectsThreeMembers() {
        assertFailsWith<IllegalArgumentException> {
            Household("h", listOf(ana, ben, PersonId("cy")))
        }
    }

    @Test
    fun householdRejectsTheSamePersonTwice() {
        assertFailsWith<IllegalArgumentException> { Household("h", listOf(ana, ana)) }
    }

    @Test
    fun escalationNoticeAllowsOnlyDaysOneToThree() {
        NoticeKind.Escalation(1)
        NoticeKind.Escalation(3)
        assertFailsWith<IllegalArgumentException> { NoticeKind.Escalation(0) }
        assertFailsWith<IllegalArgumentException> { NoticeKind.Escalation(4) }
    }

    @Test
    fun responsibleDistinguishesOnePersonFromBoth() {
        assertEquals(Responsible.Person(ana), Responsible.Person(ana))
        assertFalse(Responsible.Person(ana) == Responsible.Both)
    }

    @Test
    fun newTaskIsNotDoneNorDeleted() {
        val task = Task(
            id = "t1",
            title = "ITV",
            deadline = Deadline.DayOnly(LocalDate(2026, 12, 31)),
            responsible = Responsible.Person(ana),
            repeat = Repeat.NONE,
            status = TaskStatus.PENDING,
            createdBy = ana,
            createdAt = Instant.parse("2026-12-16T10:00:00Z"),
        )

        assertNull(task.done)
        assertNull(task.deletedAt)
    }

    @Test
    fun syncedKeepsTheValueAndThePendingWritesFlag() {
        val synced = Synced(value = "x", hasPendingWrites = true)

        assertEquals("x", synced.value)
        assertEquals(true, synced.hasPendingWrites)
    }

    @Test
    fun domainErrorsForTaskAndLinkValidationExist() {
        val errors: List<DomainError> = listOf(
            DomainError.TitleBlank,
            DomainError.TitleTooLong,
            DomainError.NameTooLong,
            DomainError.DeadlineInPast,
            DomainError.DeadlineOutOfRange,
            DomainError.LinkNotPossible,
            DomainError.UndoNotPossible,
        )

        assertEquals(7, errors.toSet().size)
    }
}
