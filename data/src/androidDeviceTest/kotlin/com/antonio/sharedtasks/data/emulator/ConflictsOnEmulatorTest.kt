package com.antonio.sharedtasks.data.emulator

import com.antonio.sharedtasks.data.emulator.EmulatorHarness.Client
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.Household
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
import com.antonio.sharedtasks.domain.task.nextTaskId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * T12 (spec 005): conflicts between two people, against the Firebase emulators.
 * A phone "offline" is a client with its network disabled: its writes wait locally and reach the server on reconnect.
 */
class ConflictsOnEmulatorTest {

    private val ana get() = EmulatorHarness.ana
    private val ben get() = EmulatorHarness.ben
    private val madrid = TimeZone.of("Europe/Madrid")
    private val couple get() = Household(EmulatorHarness.HOUSEHOLD, listOf(ana.person, ben.person))
    private val ids = java.util.concurrent.atomic.AtomicInteger()

    @Before
    fun setUp() {
        ana.goOnline()
        ben.goOnline()
        EmulatorHarness.seedHousehold()
    }

    @After
    fun tearDown() {
        ana.goOnline()
        ben.goOnline()
    }

    private fun newId(label: String) = "$label-${System.nanoTime()}"
    private fun activityId() = "act-${System.nanoTime()}-${ids.incrementAndGet()}"

    private fun task(id: String, repeat: Repeat = Repeat.NONE) = Task(
        id,
        "Boiler",
        Deadline.DayOnly(LocalDate(2027, 3, 1)),
        Responsible.Person(ana.person),
        repeat,
        TaskStatus.PENDING,
        ana.person,
        Clock.System.now(),
    )

    private fun <T> ok(result: DomainResult<T>): T = (result as? DomainResult.Success)?.value ?: error("Expected success but got $result")

    /** Starts the write now (so writes of one client keep their order) and lets it finish later. */
    private fun <T> CoroutineScopeHolder.later(block: suspend () -> T): Deferred<T> =
        scope.async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { block() }

    private class CoroutineScopeHolder(val scope: kotlinx.coroutines.CoroutineScope)

    /** Waits on ONE live listener: a new listener each time would answer from a stale local cache. */
    private suspend fun <T> awaitFlow(what: String, flow: kotlinx.coroutines.flow.Flow<T>, until: (T) -> Boolean): T {
        var last: T? = null
        try {
            return withTimeout(15.seconds) { flow.onEach { last = it }.first(until) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("Timed out: $what (last value: $last)", e)
        }
    }

    private suspend fun Client.awaitTask(what: String, id: String, until: (Task) -> Boolean = { true }): Task =
        awaitFlow("$name: $what", repository.observeTask(id).map { it?.value }) { it != null && until(it) }!!

    private suspend fun Client.awaitSynced(what: String, id: String): Task =
        awaitFlow("$name: $what", repository.observeTask(id)) { it != null && !it.hasPendingWrites }!!.value

    private suspend fun Client.awaitList(what: String, until: (List<Task>) -> Boolean): List<Task> =
        awaitFlow("$name: $what", repository.observeTasks().map { list -> list.map { it.value } }, until)

    private suspend fun createShared(id: String, repeat: Repeat = Repeat.NONE): Task {
        val created = task(id, repeat)
        ok(ana.repository.create(created, ActivityEntry(activityId(), ActivityKind.CREATED, ana.person, created.createdAt)))
        ben.awaitTask("sees $id", id)
        return ana.awaitSynced("has $id on the server", id)
    }

    private fun titleEdit(task: Task, title: String) = TaskUpdate(task.copy(title = title), emptyList())

    // FR-36: different fields by two people are both kept

    @Test
    fun changesToDifferentFieldsMadeOfflineAndOnlineAreBothKept() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val id = newId("fields")
        val before = createShared(id)
        ana.goOffline()

        val anaEdit = scopeHolder.later { ana.repository.update(before, titleEdit(before, "Ana's title")) }
        val benTask = ben.awaitSynced("has $id on the server", id)
        ok(ben.repository.update(benTask, ok(ReassignTask(benTask, Responsible.Both, couple, ben.person, activityId(), Clock.System.now()))))
        ana.goOnline()
        ok(anaEdit.await())

        for (client in listOf(ana, ben)) {
            val merged = client.awaitTask("converges", id) { it.title == "Ana's title" && it.responsible == Responsible.Both }
            assertEquals(Responsible.Both, merged.responsible)
        }
    }

    @Test
    fun aLateChangeToAnotherFieldDoesNotUndoTheTitleEditedMeanwhile() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val id = newId("late")
        val before = createShared(id)
        val benBefore = ben.awaitSynced("has $id on the server", id)
        ben.goOffline()

        // Ben's phone still shows the old title; its change only touches the responsible and arrives last.
        val benEdit = scopeHolder.later {
            ben.repository.update(benBefore, ok(ReassignTask(benBefore, Responsible.Both, couple, ben.person, activityId(), Clock.System.now())))
        }
        ok(ana.repository.update(before, titleEdit(before, "New title")))
        ben.goOnline()
        ok(benEdit.await())

        for (client in listOf(ana, ben)) {
            client.awaitTask("converges", id) { it.title == "New title" && it.responsible == Responsible.Both }
        }
        Unit
    }

    // FR-36: the same field: the last write to reach the server wins

    @Test
    fun onTheSameFieldTheLastWriteToReachTheServerWins() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val id = newId("same")
        val before = createShared(id)
        ana.goOffline()

        val anaEdit = scopeHolder.later { ana.repository.update(before, titleEdit(before, "from Ana")) }
        ok(ben.repository.update(ben.awaitSynced("has $id on the server", id), titleEdit(ben.awaitSynced("has $id on the server", id), "from Ben")))
        ana.awaitTask("still sees her own edit", id) { it.title == "from Ana" }
        ana.goOnline()
        ok(anaEdit.await())

        for (client in listOf(ana, ben)) {
            assertEquals("from Ana", client.awaitTask("converges", id) { it.title == "from Ana" }.title)
        }
    }

    // FR-36: editing against deleting: deleting wins

    @Test
    fun anEditMadeOfflineIsLostWhenThePartnerDeletedTheTaskMeanwhile() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val id = newId("delete")
        val before = createShared(id)
        ana.goOffline()

        val anaEdit = scopeHolder.later { ana.repository.update(before, titleEdit(before, "Late edit")) }
        val benTask = ben.awaitSynced("has $id on the server", id)
        ok(ben.repository.delete(benTask, ok(DeleteTask(benTask, Clock.System.now()))))
        ana.goOnline()
        val result = withTimeout(15.seconds) { anaEdit.await() }

        assertTrue("the late edit must be rejected, was $result", result is DomainResult.Failure)
        ben.awaitList("no longer lists it") { list -> list.none { it.id == id } }
        ana.awaitList("no longer lists it") { list -> list.none { it.id == id } }
        val stored = ben.awaitTask("the document is deleted and unedited", id) { it.deletedAt != null }
        assertEquals("Boiler", stored.title)
    }

    // FR-37: two people complete the same repeating task at once

    @Test
    fun twoCompletionsAtOnceLeaveOneDoneByAndOneNextTask() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val id = newId("both")
        val before = createShared(id, Repeat.MONTHLY)
        val benBefore = ben.awaitSynced("has $id on the server", id)
        ana.goOffline()
        ben.goOffline()
        val now = Clock.System.now()

        val anaDone = scopeHolder.later { ana.repository.complete(before, ok(CompleteTask(before, ana.person, activityId(), now, madrid))) }
        val benDone = scopeHolder.later { ben.repository.complete(benBefore, ok(CompleteTask(benBefore, ben.person, activityId(), now, madrid))) }
        ana.goOnline()
        ok(anaDone.await())
        ben.goOnline()
        ok(benDone.await())

        for (client in listOf(ana, ben)) {
            val done = client.awaitTask("sees it done", id) { it.status == TaskStatus.DONE }
            assertTrue(done.done!!.by in listOf(ana.person, ben.person))
            val tasks = client.awaitList("lists the next one") { list -> list.any { it.id == nextTaskId(id) } }
            assertEquals(1, tasks.count { it.id == nextTaskId(id) })
            assertEquals(1, tasks.count { it.id.startsWith(id) && it.status == TaskStatus.PENDING })
        }
    }

    // FR-34: everything done offline reaches the partner on reconnect

    @Test
    fun everythingDoneOfflineIsKeptAndReachesThePartnerOnReconnect() = runBlocking {
        val scopeHolder = CoroutineScopeHolder(this)
        val keep = newId("keep")
        val finish = newId("finish")
        val drop = newId("drop")
        val now = Clock.System.now()
        ana.goOffline()

        val keepTask = task(keep)
        val writes = mutableListOf<Deferred<DomainResult<Unit>>>()
        for (t in listOf(keepTask, task(finish), task(drop))) {
            writes += scopeHolder.later { ana.repository.create(t, ActivityEntry(activityId(), ActivityKind.CREATED, ana.person, now)) }
        }
        val edited = ok(PostponeTask(keepTask, Deadline.DayOnly(LocalDate(2027, 4, 1)), ana.person, activityId(), now, madrid))
        writes += scopeHolder.later { ana.repository.update(keepTask, edited) }
        val reassigned = ok(ReassignTask(edited.task, Responsible.Both, couple, ana.person, activityId(), now))
        writes += scopeHolder.later { ana.repository.update(edited.task, reassigned) }
        val finishTask = task(finish)
        writes += scopeHolder.later { ana.repository.complete(finishTask, ok(CompleteTask(finishTask, ana.person, activityId(), now, madrid))) }
        val dropTask = task(drop)
        writes += scopeHolder.later { ana.repository.delete(dropTask, ok(DeleteTask(dropTask, now))) }

        // While offline the person sees the result at once.
        val local = ana.awaitList("sees her offline changes") { list -> list.any { it.id == keep && it.responsible == Responsible.Both } }
        assertTrue(local.none { it.id == drop })
        assertNull(ben.repository.observeTask(keep).first()?.value)

        ana.goOnline()
        writes.forEach { ok(withTimeout(20.seconds) { it.await() }) }

        val seen = ben.awaitTask("sees the kept task", keep) { it.responsible == Responsible.Both }
        assertEquals(Deadline.DayOnly(LocalDate(2027, 4, 1)), seen.deadline)
        assertEquals(TaskStatus.DONE, ben.awaitTask("sees the finished task", finish) { it.status == TaskStatus.DONE }.status)
        assertNotNull(ben.awaitTask("sees the dropped task as deleted", drop) { it.deletedAt != null })
        ben.awaitList("does not list the dropped task") { list -> list.none { it.id == drop } }
        Unit
    }

    // NFR-3: a change reaches the partner in 5 s or less

    @Test
    fun aChangeReachesThePartnerInFiveSecondsOrLess() = runBlocking {
        val id = newId("speed")
        val before = createShared(id)
        val listening = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { ben.awaitTask("sees the change", id) { it.title == "Fast" } }
        val started = System.nanoTime()

        ok(ana.repository.update(before, titleEdit(before, "Fast")))
        listening.await()

        val seconds = (System.nanoTime() - started) / 1e9
        println("NFR-3: the change reached the partner in %.2f s".format(seconds))
        assertTrue("took $seconds s", seconds <= 5.0)
    }
}
