package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.fake.FakeHouseholdIdProvider
import com.antonio.sharedtasks.data.fake.FakeTaskSource
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.data.source.ServerTime
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.data.source.TaskWrite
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
import com.antonio.sharedtasks.domain.task.CompleteTask
import com.antonio.sharedtasks.domain.task.DeleteTask
import com.antonio.sharedtasks.domain.task.PostponeTask
import com.antonio.sharedtasks.domain.task.ReassignTask
import com.antonio.sharedtasks.domain.task.TaskUpdate
import com.antonio.sharedtasks.domain.task.UNDO_WINDOW
import com.antonio.sharedtasks.domain.task.UndoAction
import com.antonio.sharedtasks.domain.task.UndoableChange
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TaskRepositoryImplTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val couple = Household("h1", listOf(ana, ben))
    private val now = Instant.fromEpochSeconds(1_799_999_000)
    private val h = "h1"

    private val source = FakeTaskSource()
    private val households = FakeHouseholdIdProvider(h)

    // Two phones of the same couple: they share the one "server".
    private val anaPhone = TaskRepositoryImpl(source, households)
    private val benPhone = TaskRepositoryImpl(source, households)

    private fun day(y: Int, m: Int, d: Int) = Deadline.DayOnly(LocalDate(y, m, d))

    private fun task(
        id: String = "t1",
        repeat: Repeat = Repeat.NONE,
        responsible: Responsible = Responsible.Person(ana),
        deadline: Deadline = day(2027, 3, 1),
    ) = Task(id, "Boiler", deadline, responsible, repeat, TaskStatus.PENDING, ana, now)

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value

    private fun seed(task: Task) = source.seed(
        h,
        task.id,
        task.toDto().copy(
            createdAt = Timestamp(now.epochSeconds, 0),
            updatedAt = Timestamp(now.epochSeconds, 0),
        ),
    )

    private fun stored(id: String = "t1") = source.taskDocs(h).getValue(id)

    private fun lastUpdateFields(): Set<String> = (source.commits.last().first { it is TaskWrite.Update } as TaskWrite.Update).fields.keys

    // Create (FR-14, FR-25)

    @Test
    fun creatingWritesTheTaskAndItsCreatedLineInOneBatch() = runTest {
        val line = ActivityEntry("a1", ActivityKind.CREATED, ana, now)

        ok(anaPhone.create(task(), line))

        assertEquals(1, source.commits.size)
        assertEquals(listOf("Create", "AddActivity", "Count"), source.commits.single().map { it::class.simpleName })
        assertEquals("Boiler", stored().title)
        assertEquals(ActivityKind.CREATED.name, source.activityDocs(h, "t1").getValue("a1").kind)
    }

    // Writes by field (FR-36)

    @Test
    fun reassigningWritesOnlyTheResponsibleAndTheUpdateTime() = runTest {
        val before = task().also(::seed)
        val update = ok(ReassignTask(before, Responsible.Both, couple, ben, "a1", now))

        ok(anaPhone.update(before, update))

        assertEquals(setOf(TaskFields.RESPONSIBLE, TaskFields.UPDATED_AT), lastUpdateFields())
        assertEquals("BOTH", stored().responsible)
    }

    @Test
    fun postponingWritesTheDeadlineAndTheStatusAndTheirActivityLine() = runTest {
        val before = task().also(::seed)
        val update = ok(PostponeTask(before, day(2027, 4, 1), ben, "a1", now, madrid))

        ok(anaPhone.update(before, update))

        assertEquals(setOf(TaskFields.DEADLINE, TaskFields.STATUS, TaskFields.UPDATED_AT), lastUpdateFields())
        assertEquals("2027-04-01", stored().deadline.day)
        assertEquals(ActivityKind.DATE_CHANGED.name, source.activityDocs(h, "t1").getValue("a1").kind)
    }

    @Test
    fun anUpdateWithNothingToChangeWritesNothing() = runTest {
        val before = task().also(::seed)

        ok(anaPhone.update(before, TaskUpdate(before, emptyList())))

        assertTrue(source.commits.isEmpty())
    }

    @Test
    fun changesToDifferentFieldsByTwoPeopleAreBothKept() = runTest {
        val before = task().also(::seed)
        val reassign = ok(ReassignTask(before, Responsible.Both, couple, ana, "a1", now))
        val postpone = ok(PostponeTask(before, day(2027, 4, 1), ben, "a2", now, madrid))

        ok(anaPhone.update(before, reassign))
        ok(benPhone.update(before, postpone))

        assertEquals("BOTH", stored().responsible)
        assertEquals("2027-04-01", stored().deadline.day)
    }

    @Test
    fun changesToTheSameFieldKeepTheOneThatReachesTheServerLast() = runTest {
        val before = task().also(::seed)

        ok(anaPhone.update(before, ok(PostponeTask(before, day(2027, 4, 1), ana, "a1", now, madrid))))
        ok(benPhone.update(before, ok(PostponeTask(before, day(2027, 5, 1), ben, "a2", now, madrid))))

        assertEquals("2027-05-01", stored().deadline.day)
    }

    // Complete (FR-18, FR-19, FR-20, FR-37)

    @Test
    fun completingWritesTheDoneFieldsAndAskesTheServerForTheDoneTime() = runTest {
        val before = task().also(::seed)
        val result = ok(CompleteTask(before, ben, "a1", now, madrid))

        ok(anaPhone.complete(before, result))

        assertEquals(setOf(TaskFields.STATUS, TaskFields.DONE_BY, TaskFields.DONE_AT, TaskFields.UPDATED_AT), lastUpdateFields())
        val update = source.commits.last().filterIsInstance<TaskWrite.Update>().single()
        assertEquals(ServerTime, update.fields[TaskFields.DONE_AT])
        assertEquals("DONE", stored().status)
        assertEquals("ben", stored().doneBy)
        assertEquals(Timestamp(source.serverSeconds, 0), stored().doneAt)
    }

    @Test
    fun completingARepeatingTaskAlsoCreatesTheNextOneInTheSameBatch() = runTest {
        val before = task(repeat = Repeat.MONTHLY).also(::seed)
        val result = ok(CompleteTask(before, ben, "a1", now, madrid))

        ok(anaPhone.complete(before, result))

        assertEquals(1, source.commits.size)
        assertEquals(setOf("t1", "t1__1"), source.taskDocs(h).keys)
        assertEquals("2027-04-01", stored("t1__1").deadline.day)
        assertEquals("PENDING", stored("t1__1").status)
    }

    @Test
    fun completingATaskThatDoesNotRepeatCreatesNoOtherTask() = runTest {
        val before = task().also(::seed)

        ok(anaPhone.complete(before, ok(CompleteTask(before, ben, "a1", now, madrid))))

        assertEquals(setOf("t1"), source.taskDocs(h).keys)
    }

    @Test
    fun twoPeopleCompletingTheSameRepeatingTaskLeaveOneDoneByAndOneNextTask() = runTest {
        val before = task(repeat = Repeat.MONTHLY).also(::seed)

        ok(anaPhone.complete(before, ok(CompleteTask(before, ana, "a1", now, madrid))))
        source.serverSeconds += 2
        ok(benPhone.complete(before, ok(CompleteTask(before, ben, "a2", now, madrid))))

        assertEquals(setOf("t1", "t1__1"), source.taskDocs(h).keys)
        assertEquals("ben", stored().doneBy)
        assertEquals("DONE", stored().status)
        assertEquals("PENDING", stored("t1__1").status)
    }

    // Delete and the rules (FR-23, FR-36)

    @Test
    fun deletingMarksTheTaskAndAnEditByTheOtherPersonLosesToIt() = runTest {
        val before = task().also(::seed)
        val deleted = ok(DeleteTask(before, now))
        ok(anaPhone.delete(before, deleted))
        val rename = TaskUpdate(before.copy(deadline = day(2027, 9, 9)), emptyList())

        val result = benPhone.update(before, rename)

        assertEquals(DomainResult.Failure(DomainError.PermissionDenied), result)
        assertEquals("2027-03-01", stored().deadline.day)
        assertTrue(stored().deletedAt != null)
    }

    @Test
    fun undoingADeleteBringsTheTaskBack() = runTest {
        val before = task().also(::seed)
        val deleted = ok(DeleteTask(before, now))
        ok(anaPhone.delete(before, deleted))
        val undo = ok(UndoAction(UndoableChange(before, deleted, now), deleted, null, now + 3.seconds))

        ok(anaPhone.undo(deleted, undo))

        assertNull(stored().deletedAt)
    }

    @Test
    fun undoingMarkAsDoneOfARepeatingTaskReopensItAndHidesTheNextOne() = runTest {
        val before = task(repeat = Repeat.MONTHLY).also(::seed)
        val result = ok(CompleteTask(before, ben, "a1", now, madrid))
        ok(anaPhone.complete(before, result))
        val current = anaPhone.observeTask("t1").first()!!.value
        val next = anaPhone.observeTask("t1__1").first()!!.value
        val undo = ok(UndoAction(UndoableChange(before, result.completed, now, result.next), current, next, now + 3.seconds))

        ok(anaPhone.undo(current, undo))

        assertEquals("PENDING", stored().status)
        assertNull(stored().doneBy)
        assertTrue(stored("t1__1").deletedAt != null)
        assertEquals(listOf("t1"), anaPhone.observeTasks().first().map { it.value.id })
    }

    // Reading

    @Test
    fun theListsHideDeletedTasksAndCarryThePendingFlag() = runTest {
        seed(task("t1"))
        seed(task("t2").copy())
        val deleted = ok(DeleteTask(task("t2"), now))
        ok(anaPhone.delete(task("t2"), deleted))
        source.pendingTaskIds += "t1"

        val list = anaPhone.observeTasks().first()

        assertEquals(listOf("t1"), list.map { it.value.id })
        assertTrue(list.single().hasPendingWrites)
    }

    @Test
    fun theHistoryHasOnlyDoneTasksFromTheMostRecentToTheOldest() = runTest {
        seed(task("pending"))
        for ((id, seconds) in listOf("old" to 10L, "new" to 30L, "mid" to 20L)) {
            val t = task(id)
            seed(t)
            source.serverSeconds = now.epochSeconds + seconds
            ok(anaPhone.complete(t, ok(CompleteTask(t, ben, "act-$id", now, madrid))))
        }

        assertEquals(listOf("new", "mid", "old"), anaPhone.observeHistory().first().map { it.value.id })
    }

    @Test
    fun observingTheTasksFollowsTheHouseholdWhenItChanges() = runTest {
        source.seed("h2", "other", task("other").toDto().copy(createdAt = Timestamp(1, 0), updatedAt = Timestamp(1, 0)))
        seed(task("t1"))

        assertEquals(listOf("t1"), anaPhone.observeTasks().first().map { it.value.id })
        households.current.value = "h2"
        assertEquals(listOf("other"), anaPhone.observeTasks().first().map { it.value.id })
    }

    @Test
    fun aDocumentThatDoesNotMakeSenseIsLeftOutOfTheList() = runTest {
        seed(task("good"))
        source.seed(h, "bad", task("bad").toDto().copy(status = "ARCHIVED", createdAt = Timestamp(1, 0)))

        assertEquals(listOf("good"), anaPhone.observeTasks().first().map { it.value.id })
    }

    // Purge (FR-23)

    @Test
    fun purgingRemovesOnlyDeletedTasksWhoseUndoWindowHasPassedAndTheirActivity() = runTest {
        val old = task("old").also(::seed)
        val recent = task("recent").also(::seed)
        task("alive").also(::seed)
        ok(anaPhone.create(task("with-activity"), ActivityEntry("l1", ActivityKind.CREATED, ana, now)))
        val withActivity = anaPhone.observeTask("with-activity").first()!!.value

        source.serverSeconds = 1_800_000_000
        ok(anaPhone.delete(old, ok(DeleteTask(old, now))))
        ok(anaPhone.delete(withActivity, ok(DeleteTask(withActivity, now))))
        source.serverSeconds = 1_800_000_100
        ok(anaPhone.delete(recent, ok(DeleteTask(recent, now))))

        ok(anaPhone.purgeExpired(Instant.fromEpochSeconds(1_800_000_100) + 5.seconds))

        assertEquals(setOf("alive", "recent"), source.taskDocs(h).keys)
        assertTrue(source.activityDocs(h, "with-activity").isEmpty())
    }

    @Test
    fun purgingWhenNothingHasExpiredDeletesNothing() = runTest {
        seed(task("t1"))

        ok(anaPhone.purgeExpired(now + UNDO_WINDOW))

        assertEquals(setOf("t1"), source.taskDocs(h).keys)
    }

    // Errors

    @Test
    fun aFirestoreFailureBecomesADomainError() = runTest {
        source.failWith = FirebaseFirestoreException("offline", FirestoreExceptionCode.UNAVAILABLE)

        val result = anaPhone.create(task(), ActivityEntry("a1", ActivityKind.CREATED, ana, now))

        assertEquals(DomainResult.Failure(DomainError.NoConnection), result)
    }

    @Test
    fun writingWithoutAHouseholdFailsWithNotFound() = runTest {
        households.current.value = null

        val result = anaPhone.create(task(), ActivityEntry("a1", ActivityKind.CREATED, ana, now))

        assertEquals(DomainResult.Failure(DomainError.NotFound), result)
        assertTrue(source.commits.isEmpty())
    }

    // Activity (FR-26)

    @Test
    fun theActivityIsShownInChronologicalOrder() = runTest {
        val before = task().also(::seed)
        source.serverSeconds = 1_800_000_050
        ok(anaPhone.update(before, ok(ReassignTask(before, Responsible.Both, couple, ana, "second", now))))
        source.serverSeconds = 1_800_000_010
        ok(anaPhone.update(before, ok(PostponeTask(before, day(2027, 4, 1), ana, "first", now, madrid))))
        val activity = ActivityRepositoryImpl(source, households)

        assertEquals(listOf("first", "second"), activity.observeActivity("t1").first().map { it.id })
    }

    // The counter of visible tasks behind the cap of 500 (006: FR-12)

    private fun line(id: String) = ActivityEntry(id, ActivityKind.CREATED, ana, now)

    private fun moves(): List<Int> = source.commits.last().filterIsInstance<TaskWrite.Count>().map { it.delta }

    @Test
    fun creatingCountsOneMoreInTheSameBatch() = runTest {
        ok(anaPhone.create(task(), line("a1")))

        assertEquals(listOf(1), moves())
        assertEquals(1, source.count(h))
    }

    @Test
    fun deletingCountsOneLessAndUndoingCountsItBack() = runTest {
        seed(task())
        val before = task()
        val deleted = ok(DeleteTask(before, now))

        ok(anaPhone.delete(before, deleted))
        assertEquals(listOf(-1), moves())
        assertEquals(0, source.count(h))

        val undo = UndoAction(UndoableChange(before, deleted, now), deleted, null, now)
        ok(anaPhone.undo(deleted, ok(undo)))
        assertEquals(listOf(1), moves())
        assertEquals(1, source.count(h))
    }

    @Test
    fun theNextPeriodCountsOneMoreAndUndoingTheCompletionCountsItBack() = runTest {
        val before = task(repeat = Repeat.MONTHLY)
        seed(before)
        val result = ok(CompleteTask(before, ana, "a1", now, madrid))

        ok(anaPhone.complete(before, result))
        assertEquals(listOf(1), moves())
        assertEquals(2, source.count(h))

        val undo = UndoAction(UndoableChange(before, result.completed, now, result.next), result.completed, result.next, now)
        ok(anaPhone.undo(result.completed, ok(undo)))
        assertEquals(listOf(-1), moves())
        assertEquals(1, source.count(h))
    }

    @Test
    fun completingATaskThatDoesNotRepeatOrEditingItLeavesTheCounterAlone() = runTest {
        seed(task())

        ok(anaPhone.update(task(), TaskUpdate(task().copy(title = "Gas"), emptyList())))
        assertEquals(emptyList(), moves())
        val current = task().copy(title = "Gas")
        ok(anaPhone.complete(current, ok(CompleteTask(current, ana, "a2", now, madrid))))
        assertEquals(emptyList(), moves())
        assertEquals(1, source.count(h))
    }

    @Test
    fun theTaskOverTheCapIsRefusedAndNothingIsWritten() = runTest {
        source.counts[h] = 500

        val result = anaPhone.create(task(), line("a1"))

        assertEquals(DomainResult.Failure(DomainError.PermissionDenied), result)
        assertTrue(source.taskDocs(h).isEmpty())
    }
}
