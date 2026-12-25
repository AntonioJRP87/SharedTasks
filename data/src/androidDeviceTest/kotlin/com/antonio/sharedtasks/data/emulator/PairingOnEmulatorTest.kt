package com.antonio.sharedtasks.data.emulator

import android.util.Log
import com.antonio.sharedtasks.data.repository.HouseholdChangeHandler
import com.antonio.sharedtasks.data.source.FirestoreLocalDataCleaner
import com.antonio.sharedtasks.data.source.FirestorePaths
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.data.source.TaskWrite
import com.antonio.sharedtasks.domain.household.HouseholdContent
import com.antonio.sharedtasks.domain.household.LinkPolicy
import com.antonio.sharedtasks.domain.household.PairingEvent
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.firestore.Source
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * T20 (spec 006): the app against the real functions, with `LinkPolicy` as the oracle (D-7): what the server leaves in
 * Firestore must be what the policy computes from what there was before.
 */
class PairingOnEmulatorTest {

    private fun <T> ok(result: DomainResult<T>): T =
        (result as? DomainResult.Success)?.value ?: error("Expected success but got $result")

    private fun request() = RequestId("r-${System.nanoTime()}")

    private suspend fun person(name: String) = Person(name).signIn()

    private suspend fun Person.code(): InviteCode = ok(repository.getInviteCode())

    /** Two people, each alone, with every kind of task: own, of both, done, deleted, and an id that both use. */
    private suspend fun twoHomes(): Pair<Person, Person> {
        val ana = person("ana")
        val ben = person("ben")
        ana.code()
        ben.code()
        for (p in listOf(ana, ben)) {
            val tag = if (p == ana) "a" else "b"
            Server.put(
                p.householdId()!!,
                listOf(
                    Seed("$tag-mine", p.uid, p.uid, lines = 2),
                    Seed("$tag-both", "BOTH", p.uid, lines = 2),
                    Seed("$tag-done", p.uid, p.uid, doneBy = p.uid),
                    Seed("$tag-deleted", p.uid, p.uid, deleted = true),
                    Seed("same", "BOTH", p.uid),
                    Seed("same__2", p.uid, p.uid),
                ),
            )
        }
        return ana to ben
    }

    private suspend fun linked(): Pair<Person, Person> {
        val (ana, ben) = twoHomes()
        ok(ben.repository.link(ana.code().code, request()))
        return ana to ben
    }

    // FR-14

    @Test
    fun linkingLeavesWhatLinkPolicyComputes() = runBlocking {
        val (ana, ben) = twoHomes()
        val anaHome = ana.content()
        val benHome = ben.content()

        val household = ok(ben.repository.link(ana.code().code, request()))

        val expected = ok(LinkPolicy.link(anaHome, benHome, household.id)).sorted()
        assertEquals(expected, ben.content())
        assertEquals(expected, ana.content())
        assertEquals(expected.tasks.size, ben.visibleCount())
    }

    // FR-21

    @Test
    fun unlinkingLeavesWhatLinkPolicyComputes() = runBlocking {
        val (ana, ben) = linked()
        val before = ben.content()

        ok(ben.repository.unlink(request()))

        val ids = mapOf(ana.id to ana.householdId()!!, ben.id to ben.householdId()!!)
        val expected = ok(LinkPolicy.unlink(before) { ids.getValue(it) })
        for (p in listOf(ana, ben)) {
            assertEquals(expected.getValue(p.id).sorted(), p.content())
            assertEquals(expected.getValue(p.id).tasks.size, p.visibleCount())
        }
    }

    // FR-26

    @Test
    fun deletingAnAccountLeavesThePartnerWhatLinkPolicyComputes() = runBlocking {
        val (ana, ben) = linked()
        val before = ben.content()

        ok(ana.repository.deleteAccount(request()))

        val expected = ok(LinkPolicy.afterAccountDeleted(before, ana.id, ben.householdId()!!))!!.sorted()
        val kept = ben.content()
        assertEquals(expected, kept)
        assertEquals(expected.tasks.size, ben.visibleCount())
        assertTrue(kept.tasks.none { record -> record.task.createdBy == ana.id || record.activity.any { it.by == ana.id } })
        assertTrue(kept.tasks.any { it.task.createdBy == PersonId.REMOVED })
    }

    // FR-15

    @Test
    fun linkingEachOtherAtTheSameTimeMakesOneHouseholdOfTwo() = runBlocking {
        val (ana, ben) = twoHomes()
        val anaCode = ana.code().code
        val benCode = ben.code().code
        // Deleted tasks stay behind (FR-30).
        val tasks = (ana.content().tasks + ben.content().tasks).count { it.task.deletedAt == null }

        val first = async(Dispatchers.Default) { ana.repository.link(benCode, request()) }
        val second = async(Dispatchers.Default) { ben.repository.link(anaCode, request()) }
        val results = listOf(first.await(), second.await())

        assertTrue("one of them must succeed: $results", results.any { it is DomainResult.Success })
        assertEquals(ana.householdId(), ben.householdId())
        val content = ana.content()
        assertEquals(2, content.household.members.size)
        assertEquals(tasks, content.tasks.size)
    }

    // FR-35

    @Test
    fun retryingWithTheSameIdAnswersTheSameWithoutDoingItAgain() = runBlocking {
        val (ana, ben) = twoHomes()
        val code = ana.code().code
        val link = request()

        val household = ok(ben.repository.link(code, link))
        val content = ben.content()
        assertEquals(household, ok(ben.repository.link(code, link)))
        assertEquals(content, ben.content())

        val unlink = request()
        val alone = ok(ben.repository.unlink(unlink))
        val anaContent = ana.content()
        assertEquals(alone, ok(ben.repository.unlink(unlink)))
        assertEquals(anaContent, ana.content())
    }

    // FR-31, FR-32

    @Test
    fun thePhoneThatWasOfflineTellsAboutItsLostChangesAndForgetsThePartner() = runBlocking {
        val (ana, ben) = linked()
        val oldHousehold = ana.householdId()!!
        val handler = HouseholdChangeHandler(ben.households, ben.tasks, FirestoreLocalDataCleaner(ben.db), ben.user)
        val watching = launch(Dispatchers.Default) { handler.run() }
        try {
            withTimeout(20.seconds) { ben.tasks.observeTasks(oldHousehold).first { it.isNotEmpty() } }
            delay(2.seconds)
            ben.db().disableNetwork()
            val unsent = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                runCatching { ben.tasks.commit(oldHousehold, listOf(TaskWrite.Update("a-mine", mapOf(TaskFields.TITLE to "Unsent")))) }
            }
            delay(2.seconds)

            ok(ana.repository.unlink(request()))
            ben.db().enableNetwork()

            assertEquals(PairingEvent.ChangesDiscarded, withTimeout(30.seconds) { handler.events.first() })
            unsent.cancel()
            delay(3.seconds)
            val cached = runCatching {
                ben.db().document(FirestorePaths.task(oldHousehold, "a-mine")).get(Source.CACHE).exists
            }.getOrDefault(false)
            assertEquals("the partner's task is still on the phone", false, cached)
            assertTrue(ana.content().tasks.none { it.task.title == "Unsent" })
        } finally {
            watching.cancel()
        }
    }

    // NFR-1. The emulator is not the real service: the time is written down, the real one is measured in T21.

    @Test
    fun theOperationsFinishWithFiveHundredTasks() = runBlocking {
        val (ana, ben) = twoWithFiveHundred()
        timed("unlink") { ben.repository.unlink(request()) }
        assertEquals(375, ben.visibleCount())

        // The heaviest deletion is the one with a partner: her tasks have to be copied first.
        val (cleo, dan) = twoWithFiveHundred()
        timed("deleteAccount") { cleo.repository.deleteAccount(request()) }
        assertEquals(375, dan.visibleCount())
        assertNull(runCatching { cleo.householdId() }.getOrNull())
    }

    /** Two people with 250 tasks each, half of both, five lines of activity per task, just linked. */
    private suspend fun twoWithFiveHundred(): Pair<Person, Person> {
        val first = person("first")
        val second = person("second")
        first.code()
        second.code()
        for (p in listOf(first, second)) {
            val tag = p.uid.take(6)
            Server.put(p.householdId()!!, (1..250).map { Seed("$tag-$it", if (it % 2 == 0) "BOTH" else p.uid, p.uid, lines = 5) })
        }
        val code = first.code().code
        timed("link") { second.repository.link(code, request()) }
        assertEquals(500, second.visibleCount())
        return first to second
    }

    private suspend fun <T> timed(name: String, block: suspend () -> DomainResult<T>): T {
        val (result, took) = measureTimedValue { block() }
        Log.i("T20", "$name took $took")
        return ok(result)
    }
}
