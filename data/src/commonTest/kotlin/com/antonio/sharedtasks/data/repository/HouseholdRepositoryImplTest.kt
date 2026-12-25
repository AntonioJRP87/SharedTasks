package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.data.fake.FakeConnectivity
import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakeHouseholdSource
import com.antonio.sharedtasks.data.fake.FakePairingSource
import com.antonio.sharedtasks.data.fake.FakePairingSource.Call
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class HouseholdRepositoryImplTest {

    private val pairing = FakePairingSource()
    private val households = FakeHouseholdSource()
    private val connectivity = FakeConnectivity()
    private var ids = 0
    private val repository = HouseholdRepositoryImpl(
        pairing,
        households,
        FakeCurrentUser(PersonId("ana")),
        connectivity,
        newId = { "id-${++ids}" },
    )
    private val request = RequestId("request-1")
    private val alone = Household("h-ana", listOf(PersonId("ana")))
    private val pair = Household("h-both", listOf(PersonId("bea"), PersonId("ana")))

    private fun codeResponse() = PairingResponse(
        "DONE",
        householdId = "h-ana",
        inviteCode = "ABCD2345",
        inviteExpiresAt = "2026-12-25T10:30:00.000Z",
    )

    private val code = InviteCode("ABCD2345", Instant.parse("2026-12-25T10:30:00Z"))

    private suspend fun allOperations(): List<DomainResult<Any>> = listOf(
        repository.getInviteCode(),
        repository.regenerateInviteCode(request),
        repository.link("ABCD2345", request),
        repository.unlink(request),
        repository.deleteAccount(request),
    )

    @Test
    fun withoutConnectionNothingIsSent() = runTest {
        connectivity.online = false

        val results = allOperations()

        assertEquals(List(5) { DomainResult.Failure(DomainError.NoConnection) }, results)
        assertEquals(emptyList<Call>(), pairing.calls)
    }

    @Test
    fun aRetryReusesTheRequestIdOfTheCaller() = runTest {
        pairing.failure = IllegalStateException("cut")
        repository.link("ABCD2345", request)
        pairing.failure = null
        households.put("h-both", "bea", "ana")
        pairing.response = PairingResponse("DONE", householdId = "h-both")

        val retried = repository.link("ABCD2345", request)

        assertEquals(DomainResult.Success(pair), retried)
        assertEquals(List(2) { Call("link", request, "ABCD2345") }, pairing.calls)
    }

    @Test
    fun unlinkReturnsTheNewHousehold() = runTest {
        households.put("h-new", "ana")
        pairing.response = PairingResponse("DONE", householdId = "h-new")

        assertEquals(DomainResult.Success(Household("h-new", listOf(PersonId("ana")))), repository.unlink(request))
        assertEquals(listOf(Call("unlink", request)), pairing.calls)
    }

    @Test
    fun deleteAccountSendsTheRequest() = runTest {
        pairing.response = PairingResponse("DONE")

        assertEquals(DomainResult.Success(Unit), repository.deleteAccount(request))
        assertEquals(listOf(Call("deleteAccount", request)), pairing.calls)
    }

    @Test
    fun aResultThatIsNotDoneBecomesItsError() = runTest {
        pairing.response = PairingResponse("BUSY")

        assertEquals(List(5) { DomainResult.Failure(DomainError.Busy) }, allOperations())
    }

    @Test
    fun aCallThatFailsBecomesAnError() = runTest {
        pairing.failure = IllegalStateException("boom")

        assertEquals(List(5) { DomainResult.Failure(DomainError.Unknown("boom")) }, allOperations())
    }

    @Test
    fun aHouseholdThatCannotBeReadAfterLinkingIsAFailure() = runTest {
        pairing.response = PairingResponse("DONE", householdId = "h-missing")

        assertEquals(DomainResult.Failure(DomainError.NotFound), repository.link("ABCD2345", request))
    }

    @Test
    fun getInviteCodeAsksWithoutRenewingWithAnIdOfItsOwn() = runTest {
        pairing.response = codeResponse()

        assertEquals(DomainResult.Success(code), repository.getInviteCode())
        repository.getInviteCode()

        assertEquals(
            listOf(Call("inviteCode", RequestId("id-1"), false), Call("inviteCode", RequestId("id-2"), false)),
            pairing.calls,
        )
    }

    @Test
    fun regenerateAsksForANewCodeWithTheRequestId() = runTest {
        pairing.response = codeResponse()

        assertEquals(DomainResult.Success(code), repository.regenerateInviteCode(request))
        assertEquals(listOf(Call("inviteCode", request, true)), pairing.calls)
    }

    @Test
    fun aCodeThatIsMissingOrUnreadableIsAnError() = runTest {
        val expected = DomainResult.Failure(DomainError.Unknown("invite code missing"))

        listOf(
            codeResponse().copy(inviteCode = null),
            codeResponse().copy(inviteExpiresAt = null),
            codeResponse().copy(inviteExpiresAt = "tomorrow"),
        ).forEach {
            pairing.response = it
            assertEquals(expected, repository.getInviteCode())
        }
    }

    @Test
    fun theHouseholdFollowsThePointerEvenIfTheOldOneIsRefused() = runTest {
        households.put("h-ana", "ana")
        households.point("ana", "h-ana")

        val seen = coroutineScope {
            val collected = async { repository.observeHousehold().take(2).toList() }
            repeat(10) { yield() }
            households.refused += "h-ana"
            households.put("h-both", "bea", "ana")
            repeat(10) { yield() }
            households.point("ana", "h-both")
            collected.await()
        }

        assertEquals(listOf(alone, pair), seen)
        assertEquals(emptyList<Call>(), pairing.calls)
    }

    @Test
    fun aPersonWithoutHouseholdAsksForOne() = runTest {
        val seen = coroutineScope {
            val collected = async { repository.observeHousehold().first() }
            repeat(10) { yield() }
            households.put("h-ana", "ana")
            households.point("ana", "h-ana")
            collected.await()
        }

        assertEquals(alone, seen)
        assertEquals(listOf(Call("ensureHousehold", RequestId("id-1"))), pairing.calls)
    }

    @Test
    fun aHouseholdThatDisappearsIsNotCreatedAgain() = runTest {
        households.put("h-ana", "ana")
        households.point("ana", "h-ana")

        coroutineScope {
            val collected = async { repository.observeHousehold().take(2).toList() }
            repeat(10) { yield() }
            households.point("ana", null)
            repeat(10) { yield() }
            households.point("ana", "h-ana")
            repeat(10) { yield() }
            collected.cancel()
        }

        assertEquals(emptyList<Call>(), pairing.calls)
    }

    @Test
    fun withoutConnectionNoHouseholdIsAskedFor() = runTest {
        connectivity.online = false

        coroutineScope {
            val collected = async { repository.observeHousehold().first() }
            repeat(10) { yield() }
            collected.cancel()
        }

        assertEquals(emptyList<Call>(), pairing.calls)
    }
}
