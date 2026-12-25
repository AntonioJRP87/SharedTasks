package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.fake.FakeHouseholdRepository
import com.antonio.sharedtasks.domain.fake.FakePairingBackend
import com.antonio.sharedtasks.domain.fake.runNow
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Scenarios of FR-6 to FR-13 and FR-40 to FR-42 against the fake: the specification the real server must meet. */
class HouseholdRepositoryFakeTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val cy = PersonId("cy")
    private val start = Instant.parse("2026-12-16T10:00:00Z")
    private val backend = FakePairingBackend(start)

    private val anaRepo = FakeHouseholdRepository(backend, ana)
    private val benRepo = FakeHouseholdRepository(backend, ben)
    private val cyRepo = FakeHouseholdRepository(backend, cy)

    private fun record(id: String, responsible: Responsible, createdBy: PersonId) = TaskRecord(
        Task(
            id = id,
            title = "Task $id",
            deadline = Deadline.DayOnly(LocalDate(2027, 1, 10)),
            responsible = responsible,
            repeat = Repeat.NONE,
            status = TaskStatus.PENDING,
            createdBy = createdBy,
            createdAt = start,
        ),
    )

    private var requests = 0
    private fun rid() = RequestId("request-${++requests}")

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value
    private fun code(repo: FakeHouseholdRepository): String = ok(runNow { repo.getInviteCode() }).code
    private fun taskIds(person: PersonId) = backend.contentOf(person)!!.tasks.map { it.task.id }.sorted()

    private val linkFailure = DomainResult.Failure(DomainError.LinkNotPossible)

    init {
        backend.addPerson(ana, listOf(record("a1", Responsible.Person(ana), ana), record("a-both", Responsible.Both, ana)))
        backend.addPerson(ben, listOf(record("b1", Responsible.Person(ben), ben)))
        backend.addPerson(cy)
    }

    // FR-6

    @Test
    fun everyPersonStartsInAHouseholdOfTheirOwn() {
        val household = runNow { anaRepo.observeHousehold().first() }

        assertEquals(listOf(ana), household.members)
    }

    // FR-7

    @Test
    fun eachPersonHasTheirOwnUniqueCode() {
        assertNotEquals(code(anaRepo), code(benRepo))
    }

    @Test
    fun askingForTheCodeAgainGivesTheSameOneWhileItIsValid() {
        assertEquals(code(anaRepo), code(anaRepo))
    }

    @Test
    fun aCodeExpiresAfter24Hours() {
        val anaCode = code(anaRepo)
        backend.now = start + 24.hours + 1.minutes

        assertEquals(linkFailure, runNow { benRepo.link(anaCode, rid()) })
    }

    @Test
    fun regeneratingTheCodeMakesThePreviousOneStopWorking() {
        val old = code(anaRepo)
        val new = ok(runNow { anaRepo.regenerateInviteCode(rid()) }).code

        assertNotEquals(old, new)
        assertEquals(linkFailure, runNow { benRepo.link(old, rid()) })
        assertTrue(runNow { benRepo.link(new, rid()) } is DomainResult.Success)
    }

    @Test
    fun theCodesOfBothStopWorkingOnceTheyAreLinked() {
        val anaCode = code(anaRepo)
        val benCode = code(benRepo)
        runNow { benRepo.link(anaCode, rid()) }

        assertFalse(backend.hasInviteCodeOf(ana))
        assertFalse(backend.hasInviteCodeOf(ben))
        assertEquals(linkFailure, runNow { cyRepo.link(benCode, rid()) })
    }

    // FR-8, FR-9

    @Test
    fun enteringTheCodeLinksBothInOneHouseholdOfTwo() {
        val household = ok(runNow { benRepo.link(code(anaRepo), rid()) })

        assertEquals(setOf(ana, ben), household.members.toSet())
        assertEquals(backend.contentOf(ana)!!.household, backend.contentOf(ben)!!.household)
        assertEquals(2, backend.householdCount()) // the pair's household and cy's own
    }

    @Test
    fun whenTheyLinkEachOneSeesTheTasksTheOtherAlreadyHad() {
        runNow { benRepo.link(code(anaRepo), rid()) }

        assertEquals(listOf("a-both", "a1", "b1"), taskIds(ana))
        assertEquals(taskIds(ana), taskIds(ben))
        val aTask = backend.contentOf(ben)!!.tasks.single { it.task.id == "a1" }
        assertEquals(Responsible.Person(ana), aTask.task.responsible)
    }

    @Test
    fun ifBothTryToLinkAtTheSameTimeOnlyOneLinkIsMade() {
        val anaCode = code(anaRepo)
        val benCode = code(benRepo)

        val first = runNow { benRepo.link(anaCode, rid()) }
        val second = runNow { anaRepo.link(benCode, rid()) }

        assertTrue(first is DomainResult.Success)
        assertEquals(linkFailure, second)
        assertEquals(2, backend.householdCount()) // the pair's household plus cy's own
        assertEquals(backend.contentOf(ana)!!.household, backend.contentOf(ben)!!.household)
    }

    // FR-10

    @Test
    fun anUnknownCodeTheOwnCodeAndTheCodeOfSomeoneAlreadyLinkedAllFailTheSameAndChangeNothing() {
        val anaCode = code(anaRepo)
        val benCode = code(benRepo)
        runNow { cyRepo.link(benCode, rid()) } // ben and cy are now a couple
        val before = backend.snapshot()

        val unknown = runNow { anaRepo.link("NOPE9999", rid()) }
        val own = runNow { anaRepo.link(anaCode, rid()) }
        val linked = runNow { anaRepo.link(benCode, rid()) }

        assertEquals(linkFailure, unknown)
        assertEquals(unknown, own)
        assertEquals(unknown, linked)
        assertEquals(before, backend.snapshot())
    }

    // FR-11

    @Test
    fun aThirdPersonCannotJoinACouple() {
        val anaCode = code(anaRepo)
        runNow { benRepo.link(anaCode, rid()) }

        assertEquals(linkFailure, runNow { cyRepo.link(anaCode, rid()) })
        assertEquals(2, backend.contentOf(ana)!!.household.members.size)
    }

    @Test
    fun aPersonAlreadyLinkedCannotLinkWithSomeoneElse() {
        runNow { benRepo.link(code(anaRepo), rid()) }

        assertEquals(linkFailure, runNow { benRepo.link(code(cyRepo), rid()) })
    }

    // FR-12, FR-13

    @Test
    fun unlinkingLeavesEachPersonInTheirOwnHouseholdWithTheirTasksAndACopyOfThoseOfBoth() {
        runNow { benRepo.link(code(anaRepo), rid()) }

        ok(runNow { anaRepo.unlink(rid()) })

        assertEquals(listOf("a-both", "a1"), taskIds(ana))
        assertEquals(listOf("a-both", "b1"), taskIds(ben))
        assertEquals(listOf(ana), backend.contentOf(ana)!!.household.members)
        assertEquals(listOf(ben), backend.contentOf(ben)!!.household.members)
        assertEquals(Responsible.Person(ben), backend.contentOf(ben)!!.tasks.single { it.task.id == "a-both" }.task.responsible)
    }

    @Test
    fun afterUnlinkingNeitherSharesAHouseholdWithTheOtherAnyMore() {
        runNow { benRepo.link(code(anaRepo), rid()) }
        runNow { benRepo.unlink(rid()) }

        assertNotEquals(backend.contentOf(ana)!!.household.id, backend.contentOf(ben)!!.household.id)
        assertEquals(3, backend.householdCount())
    }

    @Test
    fun unlinkingWhenAloneSaysThereIsNoPartner() {
        assertEquals(DomainResult.Failure(DomainError.NoPartner), runNow { anaRepo.unlink(rid()) })
    }

    // FR-40, FR-41

    @Test
    fun deletingAnAccountLeavesThePartnerUnlinkedWithTheirTasksAndACopyOfThoseOfBoth() {
        runNow { benRepo.link(code(anaRepo), rid()) }

        ok(runNow { anaRepo.deleteAccount(rid()) })

        assertEquals(listOf("a-both", "b1"), taskIds(ben))
        assertEquals(listOf(ben), backend.contentOf(ben)!!.household.members)
        assertEquals(null, backend.contentOf(ana))
    }

    @Test
    fun afterDeletingAnAccountNothingStoredIdentifiesThatPerson() {
        runNow { benRepo.link(code(anaRepo), rid()) }

        ok(runNow { anaRepo.deleteAccount(rid()) })

        assertFalse(backend.mentions(ana))
    }

    @Test
    fun deletingTheAccountOfSomeoneWhoWasAloneRemovesEverythingOfTheirs() {
        ok(runNow { cyRepo.deleteAccount(rid()) })

        assertFalse(backend.mentions(cy))
        assertEquals(2, backend.householdCount())
    }

    // FR-42

    @Test
    fun withoutConnectionLinkingUnlinkingAndDeletingFailWithNoConnectionAndChangeNothing() {
        val anaCode = code(anaRepo)
        runNow { cyRepo.link(code(benRepo), rid()) }
        val before = backend.snapshot()
        backend.online = false

        assertEquals(DomainResult.Failure(DomainError.NoConnection), runNow { anaRepo.link("X", rid()) })
        assertEquals(DomainResult.Failure(DomainError.NoConnection), runNow { benRepo.unlink(rid()) })
        assertEquals(DomainResult.Failure(DomainError.NoConnection), runNow { benRepo.deleteAccount(rid()) })
        assertEquals(before, backend.snapshot())
        backend.online = true
        assertEquals(anaCode, code(anaRepo))
    }
}
