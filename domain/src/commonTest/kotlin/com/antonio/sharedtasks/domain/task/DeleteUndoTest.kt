package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DoneInfo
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class DeleteUndoTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val couple = Household("h", listOf(ana, ben))
    private val t0 = Instant.parse("2026-12-16T10:00:00Z")

    private fun day(y: Int, m: Int, d: Int) = Deadline.DayOnly(LocalDate(y, m, d))

    private fun task(
        deadline: Deadline = day(2026, 12, 20),
        responsible: Responsible = Responsible.Person(ana),
        repeat: Repeat = Repeat.NONE,
        status: TaskStatus = TaskStatus.PENDING,
    ) = Task(
        id = "t1",
        title = "Boiler",
        deadline = deadline,
        responsible = responsible,
        repeat = repeat,
        status = status,
        createdBy = ana,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    )

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value

    private fun undoable(before: Task, after: Task, next: Task? = null) =
        UndoableChange(before = before, after = after, at = t0, createdNext = next)

    // Delete (FR-23)

    @Test
    fun deletingMarksTheTaskAsDeletedAtThatMoment() {
        val deleted = ok(DeleteTask(task(), now = t0))

        assertEquals(t0, deleted.deletedAt)
    }

    @Test
    fun aTaskThatIsAlreadyDeletedCannotBeDeletedAgain() {
        val deleted = task().copy(deletedAt = t0)

        assertEquals(DomainResult.Failure(DomainError.NotFound), DeleteTask(deleted, now = t0))
    }

    @Test
    fun deletedTasksDoNotAppearInTheLists() {
        val kept = task()
        val gone = task().copy(id = "t2", deletedAt = t0)

        assertEquals(listOf(kept), TaskList.visible(listOf(kept, gone)))
    }

    @Test
    fun aDeletedTaskCanBePurgedOnlyOnceTheUndoWindowHasPassed() {
        val deleted = task().copy(deletedAt = t0)

        assertFalse(deleted.canBePurged(t0 + UNDO_WINDOW))
        assertTrue(deleted.canBePurged(t0 + UNDO_WINDOW + 1.milliseconds))
        assertFalse(task().canBePurged(t0 + UNDO_WINDOW + 1.seconds))
    }

    @Test
    fun theUndoWindowIsAtLeastTenSeconds() {
        assertTrue(UNDO_WINDOW >= 10.seconds)
    }

    // Undo (FR-24)

    @Test
    fun undoingAPostponeRestoresTheDeadlineAndTheStatus() {
        val before = task()
        val postponed = ok(PostponeTask(before, day(2027, 1, 10), ben, "a", t0, madrid)).task

        val result = ok(UndoAction(undoable(before, postponed), current = postponed, currentNext = null, now = t0 + 3.seconds))

        assertEquals(before, result.task)
    }

    @Test
    fun undoingAReassignRestoresTheResponsible() {
        val before = task(responsible = Responsible.Person(ana))
        val after = ok(ReassignTask(before, Responsible.Both, couple, ben, "a", t0)).task

        val result = ok(UndoAction(undoable(before, after), current = after, currentNext = null, now = t0 + 3.seconds))

        assertEquals(Responsible.Person(ana), result.task.responsible)
    }

    @Test
    fun undoingADeleteBringsTheTaskBack() {
        val before = task()
        val deleted = ok(DeleteTask(before, t0))

        val result = ok(UndoAction(undoable(before, deleted), current = deleted, currentNext = null, now = t0 + 3.seconds))

        assertNull(result.task.deletedAt)
        assertEquals(before, result.task)
    }

    @Test
    fun undoingMarkAsDoneOfATaskThatDoesNotRepeatReopensItAndRemovesNothing() {
        val before = task()
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))

        val result = ok(
            UndoAction(undoable(before, completion.completed), current = completion.completed, currentNext = null, now = t0 + 3.seconds),
        )

        assertEquals(before, result.task)
        assertNull(result.deleteTaskId)
    }

    @Test
    fun undoingMarkAsDoneOfARepeatingTaskAlsoRemovesTheNextOne() {
        val before = task(repeat = Repeat.MONTHLY)
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))
        val next = completion.next!!

        val result = ok(
            UndoAction(undoable(before, completion.completed, next), completion.completed, currentNext = next, now = t0 + 3.seconds),
        )

        assertEquals(before, result.task)
        assertEquals(next.id, result.deleteTaskId)
    }

    @Test
    fun undoingStillWorksWhenTheServerTimestampsDifferFromTheLocalOnes() {
        val before = task(repeat = Repeat.MONTHLY)
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))
        val next = completion.next!!
        // What comes back from the server: same author, but the server's own times.
        val serverDone = completion.completed.copy(done = DoneInfo(ben, t0 + 400.milliseconds))
        val serverNext = next.copy(createdAt = t0 + 400.milliseconds)

        val result = ok(UndoAction(undoable(before, completion.completed, next), serverDone, serverNext, now = t0 + 3.seconds))

        assertEquals(TaskStatus.PENDING, result.task.status)
        assertNull(result.task.done)
        assertEquals(next.id, result.deleteTaskId)
    }

    @Test
    fun ifTheNextTaskWasAlreadyRemovedThereIsNothingToRemove() {
        val before = task(repeat = Repeat.MONTHLY)
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))

        val result = ok(
            UndoAction(undoable(before, completion.completed, completion.next), completion.completed, currentNext = null, now = t0 + 3.seconds),
        )

        assertNull(result.deleteTaskId)
    }

    @Test
    fun ifSomeoneTouchedTheNextTaskUndoDoesNothingAndSaysSo() {
        val before = task(repeat = Repeat.MONTHLY)
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))
        val next = completion.next!!
        val touched = next.copy(deadline = day(2027, 3, 3))

        assertEquals(
            DomainResult.Failure(DomainError.UndoNotPossible),
            UndoAction(undoable(before, completion.completed, next), completion.completed, currentNext = touched, now = t0 + 3.seconds),
        )
    }

    @Test
    fun ifTheNextTaskWasPostponedUndoDoesNothingAndSaysSo() {
        val before = task(repeat = Repeat.MONTHLY)
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))
        val next = completion.next!!
        val postponedNext = next.copy(status = TaskStatus.POSTPONED)

        assertEquals(
            DomainResult.Failure(DomainError.UndoNotPossible),
            UndoAction(undoable(before, completion.completed, next), completion.completed, currentNext = postponedNext, now = t0 + 3.seconds),
        )
    }

    @Test
    fun ifTheOtherPersonChangedTheSameFieldUndoDoesNothingAndSaysSo() {
        val before = task()
        val postponed = ok(PostponeTask(before, day(2027, 1, 10), ben, "a", t0, madrid)).task
        val postponedAgain = postponed.copy(deadline = day(2027, 2, 1))

        assertEquals(
            DomainResult.Failure(DomainError.UndoNotPossible),
            UndoAction(undoable(before, postponed), postponedAgain, null, now = t0 + 3.seconds),
        )
    }

    @Test
    fun ifTheOtherPersonChangedAnotherFieldUndoKeepsTheirChange() {
        val before = task()
        val postponed = ok(PostponeTask(before, day(2027, 1, 10), ben, "a", t0, madrid)).task
        val renamed = postponed.copy(title = "Boiler service")

        val result = ok(UndoAction(undoable(before, postponed), renamed, null, now = t0 + 3.seconds))

        assertEquals("Boiler service", result.task.title)
        assertEquals(before.deadline, result.task.deadline)
        assertEquals(TaskStatus.PENDING, result.task.status)
    }

    @Test
    fun ifTheOtherPersonDeletedTheTaskMeanwhileUndoingAnotherGestureDoesNothing() {
        val before = task()
        val postponed = ok(PostponeTask(before, day(2027, 1, 10), ben, "a", t0, madrid)).task

        assertEquals(
            DomainResult.Failure(DomainError.UndoNotPossible),
            UndoAction(undoable(before, postponed), postponed.copy(deletedAt = t0), null, now = t0 + 3.seconds),
        )
    }

    // Window (FR-24, FR-24b)

    @Test
    fun undoIsAllowedUpToTheEndOfTheWindow() {
        val before = task()
        val deleted = ok(DeleteTask(before, t0))

        assertTrue(UndoAction(undoable(before, deleted), deleted, null, now = t0 + UNDO_WINDOW) is DomainResult.Success)
    }

    @Test
    fun undoIsNotPossibleOnceTheWindowHasPassedSoADoneTaskStaysDone() {
        val before = task()
        val completion = ok(CompleteTask(before, ben, "a", t0, madrid))

        assertEquals(
            DomainResult.Failure(DomainError.UndoNotPossible),
            UndoAction(undoable(before, completion.completed), completion.completed, null, now = t0 + UNDO_WINDOW + 1.milliseconds),
        )
    }
}
