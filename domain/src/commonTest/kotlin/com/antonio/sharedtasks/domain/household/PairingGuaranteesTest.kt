package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.fake.FakeHouseholdRepository
import com.antonio.sharedtasks.domain.fake.FakePairingBackend
import com.antonio.sharedtasks.domain.fake.runNow
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * What the server guarantees besides the result of each operation (spec 006): blocks after failed attempts (FR-17 to
 * FR-20), retries that do not repeat anything (FR-4, FR-35), "busy" while another operation runs (FR-36), the limit of
 * tasks (FR-12, FR-13) and the recent login to delete an account (FR-25). The fake is the executable specification
 * of those behaviors for the app; the real server is tested against the same rules in `functions/`.
 */
class PairingGuaranteesTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val cy = PersonId("cy")
    private val start = Instant.parse("2026-12-16T10:00:00Z")
    private val backend = FakePairingBackend(start)

    private val anaRepo = FakeHouseholdRepository(backend, ana)
    private val benRepo = FakeHouseholdRepository(backend, ben)
    private val cyRepo = FakeHouseholdRepository(backend, cy)

    private var requests = 0
    private fun rid() = RequestId("request-${++requests}")

    private fun tasks(owner: PersonId, count: Int, deleted: Int = 0) = (1..count + deleted).map { n ->
        TaskRecord(
            Task(
                id = "${owner.value}-$n",
                title = "Task $n",
                deadline = Deadline.DayOnly(LocalDate(2027, 1, 10)),
                responsible = Responsible.Person(owner),
                repeat = Repeat.NONE,
                status = TaskStatus.PENDING,
                createdBy = owner,
                createdAt = start,
                deletedAt = if (n > count) start else null,
            ),
        )
    }

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value
    private fun code(repo: FakeHouseholdRepository): String = ok(runNow { repo.getInviteCode() }).code
    private fun failure(error: DomainError) = DomainResult.Failure(error)
    private val notPossible = failure(DomainError.LinkNotPossible)

    init {
        backend.addPerson(ana)
        backend.addPerson(ben)
        backend.addPerson(cy)
    }

    /** [times] attempts with a text that is no code, each as its own request. */
    private fun fail(repo: FakeHouseholdRepository, times: Int, text: String = "WRONGCOD") =
        repeat(times) { assertEquals(notPossible, runNow { repo.link(text, rid()) }) }

    // Block by account (FR-17, FR-19)

    @Test
    fun theFifthFailureStillAnswersNotPossibleAndTheNextAttemptIsBlockedForFifteenMinutes() {
        val anaCode = code(anaRepo)
        fail(benRepo, 5)

        assertEquals(failure(DomainError.Blocked(900)), runNow { benRepo.link(anaCode, rid()) })
    }

    @Test
    fun fourFailuresDoNotBlock() {
        val anaCode = code(anaRepo)
        fail(benRepo, 4)

        assertTrue(runNow { benRepo.link(anaCode, rid()) } is DomainResult.Success)
    }

    @Test
    fun aBlockedAttemptDoesNotCountNorExtendTheBlockAndTellsTheSecondsLeft() {
        val anaCode = code(anaRepo)
        fail(benRepo, 5)
        backend.now = start + 5.minutes

        assertEquals(failure(DomainError.Blocked(600)), runNow { benRepo.link(anaCode, rid()) })
        assertEquals(failure(DomainError.Blocked(600)), runNow { benRepo.link("WRONGCOD", rid()) })
        backend.now = start + 15.minutes

        assertTrue(runNow { benRepo.link(anaCode, rid()) } is DomainResult.Success)
    }

    @Test
    fun theSecondsLeftAreRoundedUpAndNeverZero() {
        fail(benRepo, 5)
        backend.now = start + 899.seconds + 500.milliseconds

        assertEquals(failure(DomainError.Blocked(1)), runNow { benRepo.link("WRONGCOD", rid()) })
    }

    @Test
    fun whenTheBlockEndsTheCountStartsAgainFromZero() {
        val anaCode = code(anaRepo)
        fail(benRepo, 5)
        backend.now = start + 16.minutes

        fail(benRepo, 4)

        assertTrue(runNow { benRepo.link(anaCode, rid()) } is DomainResult.Success)
    }

    @Test
    fun aSuccessfulLinkPutsTheFailuresBackToZero() {
        fail(benRepo, 4)
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        ok(runNow { benRepo.unlink(rid()) })

        fail(benRepo, 4)

        assertTrue(runNow { benRepo.link(code(anaRepo), rid()) } is DomainResult.Success)
    }

    @Test
    fun theFailuresOfSomeoneAlreadyLinkedDoNotCount() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        fail(benRepo, 8)

        ok(runNow { benRepo.unlink(rid()) })

        assertTrue(runNow { benRepo.link(code(cyRepo), rid()) } is DomainResult.Success)
    }

    @Test
    fun theBlockOfOnePersonDoesNotBlockAnother() {
        fail(benRepo, 5)

        assertTrue(runNow { cyRepo.link(code(anaRepo), rid()) } is DomainResult.Success)
    }

    @Test
    fun aBlockedPersonCanStillAskForTheirOwnCode() {
        fail(benRepo, 5)

        assertTrue(runNow { benRepo.getInviteCode() } is DomainResult.Success)
    }

    // Block by typed text (FR-18)

    @Test
    fun twentyFailuresOnTheSameTextFromAnyoneBlockThatText() {
        val others = (1..4).map { PersonId("other$it") }.onEach { backend.addPerson(it) }
        val people = listOf(ana, ben, cy) + others
        assertEquals(0, backend.codeBlockedSecondsLeft("zzzzzzzz"))

        // seven people, three failures each: 21 attempts, none of them enough to block anybody
        people.forEach { person -> repeat(3) { runNow { FakeHouseholdRepository(backend, person).link("ZZZZZZZZ", rid()) } } }

        assertEquals(900, backend.codeBlockedSecondsLeft("zzzzzzzz"))
    }

    @Test
    fun nineteenFailuresOnTheSameTextDoNotBlockIt() {
        val others = (1..5).map { PersonId("other$it") }.onEach { backend.addPerson(it) }
        (others + cy).take(5).forEachIndexed { i, person ->
            repeat(if (i < 4) 4 else 3) { runNow { FakeHouseholdRepository(backend, person).link("ZZZZZZZZ", rid()) } }
        }

        assertEquals(0, backend.codeBlockedSecondsLeft("ZZZZZZZZ"))
    }

    @Test
    fun aBlockedTextStillAnswersNotPossibleAndItsFailuresStillCountForThePerson() {
        val others = (1..5).map { PersonId("other$it") }.onEach { backend.addPerson(it) }
        others.forEach { person -> repeat(4) { runNow { FakeHouseholdRepository(backend, person).link("ZZZZZZZZ", rid()) } } }
        assertEquals(900, backend.codeBlockedSecondsLeft("ZZZZZZZZ"))

        // ben has 4 failures on other texts; one more on the blocked text is his fifth
        fail(benRepo, 4)
        assertEquals(notPossible, runNow { benRepo.link("ZZZZZZZZ", rid()) })

        assertEquals(failure(DomainError.Blocked(900)), runNow { benRepo.link("WRONGCOD", rid()) })
    }

    @Test
    fun theSameTextTypedInAnotherWayIsTheSameText() {
        repeat(3) { runNow { benRepo.link("zzzz-zzzz", rid()) } }
        repeat(3) { runNow { cyRepo.link(" ZZZZ ZZZZ", rid()) } }

        assertEquals(0, backend.codeBlockedSecondsLeft("ZZZZZZZZ"))
        assertEquals(6, backend.codeFailures("zzzzzzzz"))
    }

    // Retries with the same request id (FR-4, FR-35)

    @Test
    fun repeatingASuccessfulLinkWithTheSameRequestAnswersTheSameAndDoesNothingMore() {
        val anaCode = code(anaRepo)
        val request = rid()
        val first = ok(runNow { benRepo.link(anaCode, request) })
        val households = backend.householdCount()

        assertEquals(DomainResult.Success(first), runNow { benRepo.link(anaCode, request) })
        assertEquals(households, backend.householdCount())
    }

    @Test
    fun aNewRequestAfterLinkingIsNotPossibleBecauseTheyAreAlreadyLinked() {
        val anaCode = code(anaRepo)
        ok(runNow { benRepo.link(anaCode, rid()) })

        assertEquals(notPossible, runNow { benRepo.link(anaCode, rid()) })
    }

    @Test
    fun repeatingAFailedLinkWithTheSameRequestDoesNotCountAnotherFailure() {
        val anaCode = code(anaRepo)
        val request = rid()
        repeat(10) { assertEquals(notPossible, runNow { benRepo.link("WRONGCOD", request) }) }
        fail(benRepo, 3)

        assertTrue(runNow { benRepo.link(anaCode, rid()) } is DomainResult.Success)
    }

    @Test
    fun repeatingUnlinkWithTheSameRequestAnswersTheSameAndASecondNewOneHasNoPartner() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        val request = rid()
        val first = ok(runNow { benRepo.unlink(request) })
        val households = backend.householdCount()

        assertEquals(DomainResult.Success(first), runNow { benRepo.unlink(request) })
        assertEquals(households, backend.householdCount())
        assertEquals(failure(DomainError.NoPartner), runNow { benRepo.unlink(rid()) })
    }

    @Test
    fun repeatingDeleteAccountIsHarmlessAndLeavesNothingNew() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        val request = rid()
        ok(runNow { anaRepo.deleteAccount(request) })
        val before = backend.snapshot()

        assertEquals(DomainResult.Success(Unit), runNow { anaRepo.deleteAccount(request) })

        assertEquals(before, backend.snapshot())
        assertFalse(backend.mentions(ana))
    }

    @Test
    fun repeatingRegenerateWithTheSameRequestGivesTheSameCodeAndANewRequestGivesAnother() {
        val old = code(anaRepo)
        val request = rid()
        val fresh = ok(runNow { anaRepo.regenerateInviteCode(request) })

        assertNotEquals(old, fresh.code)
        assertEquals(DomainResult.Success(fresh), runNow { anaRepo.regenerateInviteCode(request) })
        assertNotEquals(fresh.code, ok(runNow { anaRepo.regenerateInviteCode(rid()) }).code)
    }

    @Test
    fun theFakeMakesCodesLikeTheRealOnes() {
        assertTrue(InviteCodes.isWellFormed(code(anaRepo)))
        assertTrue(InviteCodes.isWellFormed(ok(runNow { anaRepo.regenerateInviteCode(rid()) }).code))
    }

    @Test
    fun aBlockedAnswerIsNotKeptSoTheSameRequestWorksOnceTheBlockEnds() {
        val anaCode = code(anaRepo)
        fail(benRepo, 5)
        val request = rid()
        assertEquals(failure(DomainError.Blocked(900)), runNow { benRepo.link(anaCode, request) })

        backend.now = start + 16.minutes

        assertTrue(runNow { benRepo.link(anaCode, request) } is DomainResult.Success)
    }

    @Test
    fun twoPeopleUsingTheSameRequestIdDoNotShareTheAnswer() {
        val request = RequestId("the-same")
        val anaCode = code(anaRepo)
        backend.addPerson(PersonId("dan"))
        val danRepo = FakeHouseholdRepository(backend, PersonId("dan"))
        val danCode = code(danRepo)

        val first = ok(runNow { benRepo.link(anaCode, request) })
        val second = ok(runNow { cyRepo.link(danCode, request) })

        assertNotEquals(first, second)
        assertEquals(setOf(cy, PersonId("dan")), second.members.toSet())
    }

    // Busy (FR-36)

    @Test
    fun linkingWhileSomethingElseHoldsTheRequesterTheOwnerOrBothIsBusyAndChangesNothing() {
        val anaCode = code(anaRepo)
        val before = backend.snapshot()

        for (held in listOf(ben, ana)) {
            backend.holdLock(held)
            assertEquals(failure(DomainError.Busy), runNow { benRepo.link(anaCode, rid()) })
            backend.releaseLock(held)
        }

        assertEquals(before, backend.snapshot())
    }

    @Test
    fun unlinkingWhileThePartnerOrOneselfIsHeldIsBusy() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        val before = backend.snapshot()

        for (held in listOf(ana, ben)) {
            backend.holdLock(held)
            assertEquals(failure(DomainError.Busy), runNow { benRepo.unlink(rid()) })
            backend.releaseLock(held)
        }

        assertEquals(before, backend.snapshot())
    }

    @Test
    fun deletingAnAccountWhileThePartnerOrOneselfIsHeldIsBusy() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        val before = backend.snapshot()

        for (held in listOf(ana, ben)) {
            backend.holdLock(held)
            assertEquals(failure(DomainError.Busy), runNow { anaRepo.deleteAccount(rid()) })
            backend.releaseLock(held)
        }

        assertEquals(before, backend.snapshot())
    }

    @Test
    fun aBusyAnswerIsNotKeptSoTheSameRequestWorksOnceTheOtherOperationEnds() {
        val anaCode = code(anaRepo)
        val request = rid()
        backend.holdLock(ana)
        assertEquals(failure(DomainError.Busy), runNow { benRepo.link(anaCode, request) })

        backend.releaseLock(ana)

        assertTrue(runNow { benRepo.link(anaCode, request) } is DomainResult.Success)
    }

    @Test
    fun aBusyAnswerDoesNotCountAsAFailedAttempt() {
        backend.holdLock(ben)
        repeat(8) { assertEquals(failure(DomainError.Busy), runNow { benRepo.link("WRONGCOD", rid()) }) }
        backend.releaseLock(ben)

        assertTrue(runNow { benRepo.link(code(anaRepo), rid()) } is DomainResult.Success)
    }

    @Test
    fun bothDeletingAtTheSameTimeOneRunsTheOtherIsBusyAndRetryingAloneDeletesEverything() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })

        backend.holdLock(ana) // ana's deletion is running
        assertEquals(failure(DomainError.Busy), runNow { benRepo.deleteAccount(rid()) })
        backend.releaseLock(ana)
        ok(runNow { anaRepo.deleteAccount(rid()) })
        ok(runNow { benRepo.deleteAccount(rid()) })

        assertFalse(backend.mentions(ana))
        assertFalse(backend.mentions(ben))
    }

    // Limit of tasks (FR-12, FR-13)

    @Test
    fun linkingIsRefusedWhenTheTwoTogetherWouldPassFiveHundredTasksAndChangesNothing() {
        backend.addPerson(PersonId("big1"), tasks(PersonId("big1"), 300))
        backend.addPerson(PersonId("big2"), tasks(PersonId("big2"), 201))
        val big1 = FakeHouseholdRepository(backend, PersonId("big1"))
        val big2 = FakeHouseholdRepository(backend, PersonId("big2"))
        val big1Code = code(big1)
        val before = backend.snapshot()

        assertEquals(failure(DomainError.HouseholdTooLarge), runNow { big2.link(big1Code, rid()) })

        assertEquals(before, backend.snapshot())
    }

    @Test
    fun exactlyFiveHundredTasksTogetherCanLink() {
        backend.addPerson(PersonId("big1"), tasks(PersonId("big1"), 250))
        backend.addPerson(PersonId("big2"), tasks(PersonId("big2"), 250))
        val big1 = FakeHouseholdRepository(backend, PersonId("big1"))
        val big2 = FakeHouseholdRepository(backend, PersonId("big2"))

        assertTrue(runNow { big2.link(code(big1), rid()) } is DomainResult.Success)
    }

    @Test
    fun deletedTasksDoNotCountForTheLimit() {
        backend.addPerson(PersonId("big1"), tasks(PersonId("big1"), 300, deleted = 100))
        backend.addPerson(PersonId("big2"), tasks(PersonId("big2"), 200))
        val big1 = FakeHouseholdRepository(backend, PersonId("big1"))
        val big2 = FakeHouseholdRepository(backend, PersonId("big2"))

        assertTrue(runNow { big2.link(code(big1), rid()) } is DomainResult.Success)
    }

    @Test
    fun aTooLargeAnswerIsKeptForTheSameRequestAndTheFailureIsNotCounted() {
        backend.addPerson(PersonId("big1"), tasks(PersonId("big1"), 300))
        backend.addPerson(PersonId("big2"), tasks(PersonId("big2"), 201))
        val big1 = FakeHouseholdRepository(backend, PersonId("big1"))
        val big2 = FakeHouseholdRepository(backend, PersonId("big2"))
        val big1Code = code(big1)
        val request = rid()

        repeat(7) { assertEquals(failure(DomainError.HouseholdTooLarge), runNow { big2.link(big1Code, request) }) }
        repeat(7) { assertEquals(failure(DomainError.HouseholdTooLarge), runNow { big2.link(big1Code, rid()) }) }
    }

    // Recent login to delete an account (FR-25)

    @Test
    fun withoutARecentLoginDeletingTheAccountChangesNothingAndAsksForIt() {
        ok(runNow { benRepo.link(code(anaRepo), rid()) })
        val before = backend.snapshot()
        backend.now = start + 5.minutes + 1.seconds

        assertEquals(failure(DomainError.RecentLoginRequired), runNow { anaRepo.deleteAccount(rid()) })

        assertEquals(before, backend.snapshot())
    }

    @Test
    fun exactlyFiveMinutesAfterTheLoginIsStillRecent() {
        backend.now = start + 5.minutes

        assertEquals(DomainResult.Success(Unit), runNow { cyRepo.deleteAccount(rid()) })
    }

    @Test
    fun afterSigningInAgainTheSameRequestSucceeds() {
        val request = rid()
        backend.now = start + 30.minutes
        assertEquals(failure(DomainError.RecentLoginRequired), runNow { cyRepo.deleteAccount(request) })

        backend.reauthenticate(cy)

        assertEquals(DomainResult.Success(Unit), runNow { cyRepo.deleteAccount(request) })
    }

    @Test
    fun theRecentLoginIsCheckedBeforeAnythingElse() {
        backend.holdLock(cy)
        backend.now = start + 30.minutes

        assertEquals(failure(DomainError.RecentLoginRequired), runNow { cyRepo.deleteAccount(rid()) })
    }

    // No connection comes first (FR-34 of spec 005)

    @Test
    fun withoutConnectionNothingIsAnsweredFromWhatWasKept() {
        val anaCode = code(anaRepo)
        val request = rid()
        ok(runNow { benRepo.link(anaCode, request) })
        backend.online = false

        assertEquals(failure(DomainError.NoConnection), runNow { benRepo.link(anaCode, request) })
    }
}
