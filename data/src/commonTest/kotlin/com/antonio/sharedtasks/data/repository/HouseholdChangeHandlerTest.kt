package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakeHouseholdSource
import com.antonio.sharedtasks.data.fake.FakeLocalDataCleaner
import com.antonio.sharedtasks.data.fake.FakeTaskSource
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.domain.household.PairingEvent
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class HouseholdChangeHandlerTest {

    private val households = FakeHouseholdSource()
    private val tasks = FakeTaskSource()
    private var listenersAtClear = -1
    private val cleaner: FakeLocalDataCleaner =
        FakeLocalDataCleaner { listenersAtClear = households.memberships.subscriptionCount.value }
    private val handler = HouseholdChangeHandler(households, tasks, cleaner, FakeCurrentUser(PersonId("ana")))

    private val task = Task(
        "t1",
        "Boiler",
        Deadline.DayOnly(LocalDate(2027, 3, 1)),
        Responsible.Person(PersonId("ana")),
        Repeat.NONE,
        TaskStatus.PENDING,
        PersonId("ana"),
        Instant.fromEpochSeconds(1_800_000_000),
    )

    private suspend fun settle() = repeat(30) { yield() }

    /** Runs the handler while [steps] move the server around. */
    private suspend fun watching(steps: suspend () -> Unit) = coroutineScope {
        val running = launch { handler.run() }
        settle()
        steps()
        settle()
        running.cancel()
    }

    private suspend fun moveTo(householdId: String?, vararg members: String) {
        if (householdId != null) households.put(householdId, *members)
        households.point("ana", householdId)
        settle()
    }

    private suspend fun edit(householdId: String, pending: Boolean) {
        if (pending) tasks.pendingTaskIds += "t1" else tasks.pendingTaskIds -= "t1"
        tasks.seed(householdId, "t1", task.toDto())
        settle()
    }

    private suspend fun event(): PairingEvent? = withTimeoutOrNull(50.milliseconds) { handler.events.first() }

    @Test
    fun unlinkingWithUnsentChangesTellsAndClears() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            edit("pair", pending = true)
            moveTo("alone", "ana")
        }

        assertEquals(PairingEvent.ChangesDiscarded, event())
        assertNull(event())
        assertEquals(1, cleaner.clears)
    }

    @Test
    fun unlinkingWithEverythingSentOnlyClears() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            edit("pair", pending = true)
            edit("pair", pending = false)
            moveTo("alone", "ana")
        }

        assertNull(event())
        assertEquals(1, cleaner.clears)
    }

    @Test
    fun linkingDoesNotClearButTellsAboutUnsentChanges() = runTest {
        watching {
            moveTo("alone", "ana")
            edit("alone", pending = true)
            moveTo("pair", "bea", "ana")
        }

        assertEquals(PairingEvent.ChangesDiscarded, event())
        assertEquals(0, cleaner.clears)
    }

    @Test
    fun aRefusedOldListenerDoesNotForgetTheUnsentChanges() = runTest {
        watching {
            moveTo("alone", "ana")
            edit("alone", pending = true)
            tasks.refused += "alone"
            households.refused += "alone"
            households.put("alone", "ana")
            tasks.refresh()
            settle()
            moveTo("pair", "bea", "ana")
        }

        assertEquals(PairingEvent.ChangesDiscarded, event())
    }

    @Test
    fun theUnsentChangesAreToldOnlyOnce() = runTest {
        watching {
            moveTo("alone", "ana")
            edit("alone", pending = true)
            moveTo("pair", "bea", "ana")
            event()
            moveTo("alone2", "ana")
        }

        assertNull(event())
        assertEquals(1, cleaner.clears)
    }

    @Test
    fun theFirstHouseholdSeenIsNotAChange() = runTest {
        tasks.pendingTaskIds += "t1"
        tasks.seed("pair", "t1", task.toDto())
        households.put("pair", "ana", "bea")
        households.point("ana", "pair")

        watching {}

        assertNull(event())
        assertEquals(0, cleaner.clears)
    }

    @Test
    fun withoutNewsFromTheServerNothingIsDetected() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            edit("pair", pending = true)
            // The partner unlinked, but the pointer of this phone has not arrived yet.
            households.put("alone", "ana")
        }

        assertNull(event())
        assertEquals(0, cleaner.clears)
    }

    @Test
    fun nothingHappensUntilTheNewHouseholdCanBeRead() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            households.point("ana", "later")
            settle()
            assertEquals(0, cleaner.clears)
            households.put("later", "ana")
        }

        assertEquals(1, cleaner.clears)
    }

    @Test
    fun aPointerThatDisappearsClearsWhatWasShared() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            moveTo(null)
        }

        assertEquals(1, cleaner.clears)
    }

    @Test
    fun listenersAreClosedWhileClearingAndOpenedAgainAfterwards() = runTest {
        watching {
            moveTo("pair", "ana", "bea")
            moveTo("alone", "ana")
            moveTo("pair2", "ana", "bea")
            edit("pair2", pending = true)
            moveTo("alone2", "ana")
        }

        assertEquals(0, listenersAtClear)
        assertEquals(2, cleaner.clears)
        assertEquals(PairingEvent.ChangesDiscarded, event())
    }
}
