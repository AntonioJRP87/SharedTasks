package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DoneInfo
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class CompleteTaskTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val now = Instant.parse("2026-12-16T10:00:00Z")

    private fun task(
        id: String = "t1",
        responsible: Responsible = Responsible.Both,
        repeat: Repeat = Repeat.NONE,
        deadline: Deadline = Deadline.DayOnly(LocalDate(2026, 12, 20)),
        status: TaskStatus = TaskStatus.PENDING,
    ) = Task(
        id = id,
        title = "ITV",
        deadline = deadline,
        responsible = responsible,
        repeat = repeat,
        status = status,
        createdBy = ana,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    )

    private fun complete(task: Task, by: PersonId = ana, activityId: String = "a1") =
        (CompleteTask(task, by, activityId, now, madrid) as DomainResult.Success).value

    @Test
    fun completingATaskOfBothLeavesItDoneWithWhoAndWhen() {
        val result = complete(task(responsible = Responsible.Both), by = ben)

        assertEquals(TaskStatus.DONE, result.completed.status)
        assertEquals(DoneInfo(by = ben, at = now), result.completed.done)
        assertEquals(Responsible.Both, result.completed.responsible)
    }

    @Test
    fun completingKeepsTheTitleDeadlineAndResponsible() {
        val original = task(responsible = Responsible.Person(ben))

        val completed = complete(original, by = ana).completed

        assertEquals(original.copy(status = TaskStatus.DONE, done = DoneInfo(ana, now)), completed)
    }

    @Test
    fun completingWritesADoneLineInTheActivity() {
        val entry = complete(task(), by = ben, activityId = "act-9").activity

        assertEquals(ActivityEntry(id = "act-9", kind = ActivityKind.DONE, by = ben, at = now), entry)
    }

    @Test
    fun aTaskThatDoesNotRepeatCreatesNoNextTask() {
        assertNull(complete(task(repeat = Repeat.NONE)).next)
    }

    @Test
    fun aRepeatingTaskCreatesTheNextOneWithTheNextPeriodDeadline() {
        val result = complete(task(repeat = Repeat.MONTHLY, deadline = Deadline.DayOnly(LocalDate(2027, 1, 31))))

        assertEquals(Deadline.DayOnly(LocalDate(2027, 2, 28)), result.next?.deadline)
    }

    @Test
    fun theNextTaskKeepsTitleResponsibleAndRepeatAndStartsPendingWithNoDoneInfo() {
        val original = task(responsible = Responsible.Person(ben), repeat = Repeat.YEARLY)

        val next = complete(original, by = ana).next!!

        assertEquals(original.title, next.title)
        assertEquals(original.responsible, next.responsible)
        assertEquals(Repeat.YEARLY, next.repeat)
        assertEquals(TaskStatus.PENDING, next.status)
        assertNull(next.done)
        assertNull(next.deletedAt)
        assertEquals(original.createdBy, next.createdBy)
        assertEquals(now, next.createdAt)
    }

    @Test
    fun theNextTaskHasADeterministicIdDifferentFromTheCompletedOne() {
        val next = complete(task(id = "abc", repeat = Repeat.MONTHLY)).next!!

        assertEquals("abc__1", next.id)
    }

    @Test
    fun twoPeopleCompletingTheSameTaskGetTheSameNextTaskAndASingleDoneInfoEach() {
        val repeating = task(repeat = Repeat.MONTHLY)

        val byAna = complete(repeating, by = ana, activityId = "x")
        val byBen = complete(repeating, by = ben, activityId = "y")

        assertEquals(byAna.next, byBen.next)
        assertEquals(ana, byAna.completed.done?.by)
        assertEquals(ben, byBen.completed.done?.by)
    }

    @Test
    fun whenTheNextPeriodIsOutOfRangeTheTaskIsStillCompletedWithoutANextOne() {
        val last = task(repeat = Repeat.YEARLY, deadline = Deadline.DayOnly(LocalDate(2100, 12, 31)))

        val result = complete(last)

        assertEquals(TaskStatus.DONE, result.completed.status)
        assertNull(result.next)
    }

    @Test
    fun aDeletedTaskCannotBeCompleted() {
        val deleted = task().copy(deletedAt = now)

        assertEquals(DomainResult.Failure(DomainError.NotFound), CompleteTask(deleted, ana, "a1", now, madrid))
    }

    // Ids of the next tasks

    @Test
    fun nextTaskIdsCountUpFromTheRootIdSoTheyNeverGrow() {
        assertEquals("abc__1", nextTaskId("abc"))
        assertEquals("abc__2", nextTaskId("abc__1"))
        assertEquals("abc__10", nextTaskId("abc__9"))
    }

    @Test
    fun anIdWithAnotherDoubleUnderscoreSuffixIsTreatedAsARoot() {
        assertEquals("a__b__1", nextTaskId("a__b"))
    }

    // History (FR-19)

    @Test
    fun historyListsDoneTasksFromTheMostRecentToTheOldest() {
        fun done(id: String, at: String) =
            task(id = id, status = TaskStatus.DONE).copy(done = DoneInfo(ana, Instant.parse(at)))

        val history = TaskHistory.of(
            listOf(
                done("old", "2026-01-01T10:00:00Z"),
                task(id = "pending"),
                done("new", "2026-12-01T10:00:00Z"),
                done("mid", "2026-06-01T10:00:00Z"),
            ),
        )

        assertEquals(listOf("new", "mid", "old"), history.map { it.id })
    }

    @Test
    fun historyDoesNotIncludeDeletedTasks() {
        val deleted = task(id = "gone", status = TaskStatus.DONE)
            .copy(done = DoneInfo(ana, now), deletedAt = now)

        assertTrue(TaskHistory.of(listOf(deleted)).isEmpty())
    }

    @Test
    fun historyKeepsWhoDidItAndWhoWasResponsible() {
        val doneTask = task(responsible = Responsible.Person(ben), status = TaskStatus.DONE)
            .copy(done = DoneInfo(ana, now))

        val entry = TaskHistory.of(listOf(doneTask)).single()

        assertEquals(Responsible.Person(ben), entry.responsible)
        assertEquals(ana, entry.done?.by)
    }
}
