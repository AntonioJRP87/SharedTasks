package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class PostponeReassignTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val now = Instant.parse("2026-12-16T10:00:00Z") // 16 Dec, 11:00 in Madrid

    private val couple = Household("h", listOf(ana, ben))
    private val alone = Household("h", listOf(ana))

    private fun day(y: Int, m: Int, d: Int) = Deadline.DayOnly(LocalDate(y, m, d))

    private fun task(deadline: Deadline = day(2026, 12, 20), responsible: Responsible = Responsible.Person(ana), status: TaskStatus = TaskStatus.PENDING) =
        Task(
            id = "t1",
            title = "Boiler",
            deadline = deadline,
            responsible = responsible,
            repeat = Repeat.NONE,
            status = status,
            createdBy = ana,
            createdAt = Instant.parse("2026-01-01T00:00:00Z"),
        )

    private fun postpone(task: Task, to: Deadline) = PostponeTask(task, to, by = ben, activityId = "act", now = now, zone = madrid)

    private fun reassign(task: Task, to: Responsible, household: Household = couple) =
        ReassignTask(task, to, household, by = ben, activityId = "act", now = now)

    // Postpone (FR-16, FR-21, FR-25)

    @Test
    fun postponingSavesTheNewDeadlineAndMarksTheTaskAsPostponed() {
        val result = (postpone(task(), day(2027, 1, 10)) as DomainResult.Success).value

        assertEquals(day(2027, 1, 10), result.task.deadline)
        assertEquals(TaskStatus.POSTPONED, result.task.status)
    }

    @Test
    fun postponingWritesADateChangedLineWithTheNewDate() {
        val result = (postpone(task(), day(2027, 1, 10)) as DomainResult.Success).value

        assertEquals(
            listOf(ActivityEntry("act", ActivityKind.DATE_CHANGED, by = ben, at = now, detail = "2027-01-10")),
            result.activity,
        )
    }

    @Test
    fun postponingToAPastDayIsRejected() {
        assertEquals(DomainResult.Failure(DomainError.DeadlineInPast), postpone(task(), day(2026, 12, 15)))
    }

    @Test
    fun postponingToADateOutOfRangeIsRejected() {
        assertEquals(DomainResult.Failure(DomainError.DeadlineOutOfRange), postpone(task(), day(2101, 1, 1)))
    }

    @Test
    fun postponingAnOverdueTaskToAFutureDayIsAllowed() {
        val result = (postpone(task(deadline = day(2026, 12, 1)), day(2026, 12, 30)) as DomainResult.Success).value

        assertEquals(TaskStatus.POSTPONED, result.task.status)
    }

    @Test
    fun postponingToTheSameDeadlineChangesNothingAndWritesNoLine() {
        val original = task()

        val result = (postpone(original, original.deadline) as DomainResult.Success).value

        assertEquals(original, result.task)
        assertEquals(emptyList(), result.activity)
    }

    @Test
    fun postponingADayAndTimeDeadlineWritesTheInstantAsDetail() {
        val to = Deadline.DayAndTime(Instant.parse("2027-01-10T08:00:00Z"))

        val result = (postpone(task(), to) as DomainResult.Success).value

        assertEquals("2027-01-10T08:00:00Z", result.activity.single().detail)
    }

    @Test
    fun aDeletedTaskCannotBePostponedOrReassigned() {
        val deleted = task().copy(deletedAt = now)

        assertEquals(DomainResult.Failure(DomainError.NotFound), postpone(deleted, day(2027, 1, 10)))
        assertEquals(DomainResult.Failure(DomainError.NotFound), reassign(deleted, Responsible.Person(ben)))
    }

    // Reassign (FR-22, FR-25, FR-6)

    @Test
    fun reassigningSavesTheNewResponsibleAndWritesAReassignedLine() {
        val result = (reassign(task(), Responsible.Person(ben)) as DomainResult.Success).value

        assertEquals(Responsible.Person(ben), result.task.responsible)
        assertEquals(
            listOf(ActivityEntry("act", ActivityKind.REASSIGNED, by = ben, at = now, detail = "ben")),
            result.activity,
        )
    }

    @Test
    fun reassigningToBothIsAllowedInACouple() {
        val result = (reassign(task(), Responsible.Both) as DomainResult.Success).value

        assertEquals(Responsible.Both, result.task.responsible)
        assertEquals("BOTH", result.activity.single().detail)
    }

    @Test
    fun reassigningKeepsTheStatusAndTheDeadline() {
        val original = task(status = TaskStatus.POSTPONED)

        val result = (reassign(original, Responsible.Both) as DomainResult.Success).value

        assertEquals(original.copy(responsible = Responsible.Both), result.task)
    }

    @Test
    fun reassigningToTheSameResponsibleChangesNothingAndWritesNoLine() {
        val original = task(responsible = Responsible.Person(ana))

        val result = (reassign(original, Responsible.Person(ana)) as DomainResult.Success).value

        assertEquals(original, result.task)
        assertEquals(emptyList(), result.activity)
    }

    @Test
    fun beforeLinkingOnlyThePersonThemselvesCanBeResponsible() {
        assertEquals(
            DomainResult.Failure(DomainError.ResponsibleNotAllowed),
            reassign(task(), Responsible.Person(ben), household = alone),
        )
        assertEquals(
            DomainResult.Failure(DomainError.ResponsibleNotAllowed),
            reassign(task(), Responsible.Both, household = alone),
        )
        assertEquals(DomainResult.Success(Unit), ResponsiblePolicy.validate(Responsible.Person(ana), alone))
    }

    @Test
    fun aPersonOutsideTheHouseholdCannotBeResponsible() {
        assertEquals(
            DomainResult.Failure(DomainError.ResponsibleNotAllowed),
            reassign(task(), Responsible.Person(PersonId("stranger"))),
        )
    }

    // Postponed status (FR-21)

    @Test
    fun aPostponedTaskIsStillPostponedBeforeItsNewDeadlineDay() {
        val postponed = task(deadline = day(2026, 12, 20), status = TaskStatus.POSTPONED)

        assertEquals(TaskStatus.POSTPONED, postponed.effectiveStatus(now, madrid))
    }

    @Test
    fun aPostponedTaskIsPendingAgainOnItsNewDeadlineDay() {
        val postponed = task(deadline = day(2026, 12, 16), status = TaskStatus.POSTPONED)

        assertEquals(TaskStatus.PENDING, postponed.effectiveStatus(now, madrid))
    }

    @Test
    fun aPostponedTaskPastItsDeadlineIsPendingAgain() {
        val postponed = task(deadline = day(2026, 12, 10), status = TaskStatus.POSTPONED)

        assertEquals(TaskStatus.PENDING, postponed.effectiveStatus(now, madrid))
    }

    @Test
    fun theNewDeadlineDayIsCalculatedInTheDeviceZone() {
        val postponed = task(deadline = day(2026, 12, 17), status = TaskStatus.POSTPONED)
        val lateUtc = Instant.parse("2026-12-16T23:30:00Z") // already 17 Dec in Madrid

        assertEquals(TaskStatus.PENDING, postponed.effectiveStatus(lateUtc, madrid))
        assertEquals(TaskStatus.POSTPONED, postponed.effectiveStatus(lateUtc, TimeZone.UTC))
    }

    @Test
    fun pendingAndDoneTasksKeepTheirStatus() {
        assertEquals(TaskStatus.PENDING, task(status = TaskStatus.PENDING).effectiveStatus(now, madrid))
        assertEquals(TaskStatus.DONE, task(status = TaskStatus.DONE).effectiveStatus(now, madrid))
    }
}
