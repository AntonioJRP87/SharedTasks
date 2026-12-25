package com.antonio.sharedtasks.data.mapper

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the server answers (spec 006, FR-3) and the result the rest of the app sees. */
class PairingResultMapperTest {

    private fun response(result: String, retryAfterSeconds: Int? = null, householdId: String? = null) =
        PairingResponse(result = result, retryAfterSeconds = retryAfterSeconds, householdId = householdId)

    private fun failure(error: DomainError) = DomainResult.Failure(error)

    @Test
    fun doneIsASuccessThatKeepsWhatTheServerSent() {
        val done = PairingResponse("DONE", householdId = "h_1", inviteCode = "ABCD2345", inviteExpiresAt = "2026-12-17T10:00:00.000Z")

        assertEquals(DomainResult.Success(done), done.toDomainResult())
    }

    @Test
    fun notPossibleIsLinkNotPossible() {
        assertEquals(failure(DomainError.LinkNotPossible), response("NOT_POSSIBLE").toDomainResult())
    }

    @Test
    fun blockedKeepsTheSecondsToWait() {
        assertEquals(failure(DomainError.Blocked(754)), response("BLOCKED", retryAfterSeconds = 754).toDomainResult())
    }

    @Test
    fun blockedNeverSaysZeroSeconds() {
        assertEquals(failure(DomainError.Blocked(1)), response("BLOCKED", retryAfterSeconds = 0).toDomainResult())
    }

    @Test
    fun blockedWithoutSecondsIsAnUnexpectedAnswerNotAnInventedWait() {
        val result = response("BLOCKED").toDomainResult()

        assertEquals(true, result is DomainResult.Failure && result.error is DomainError.Unknown)
    }

    @Test
    fun busyIsBusy() {
        assertEquals(failure(DomainError.Busy), response("BUSY").toDomainResult())
    }

    @Test
    fun noPartnerIsNoPartner() {
        assertEquals(failure(DomainError.NoPartner), response("NO_PARTNER").toDomainResult())
    }

    @Test
    fun tooLargeIsHouseholdTooLarge() {
        assertEquals(failure(DomainError.HouseholdTooLarge), response("TOO_LARGE").toDomainResult())
    }

    @Test
    fun recentLoginRequiredIsRecentLoginRequired() {
        assertEquals(failure(DomainError.RecentLoginRequired), response("RECENT_LOGIN_REQUIRED").toDomainResult())
    }

    @Test
    fun aResultThatIsNotInTheListIsAnUnexpectedAnswerThatNamesIt() {
        assertEquals(failure(DomainError.Unknown("unexpected result: SOMETHING_NEW")), response("SOMETHING_NEW").toDomainResult())
    }

    @Test
    fun theWordsAreExactSoALowercaseOneIsNotTakenForDone() {
        assertEquals(failure(DomainError.Unknown("unexpected result: done")), response("done").toDomainResult())
    }

    @Test
    fun onlyDoneIsASuccess() {
        val others = listOf("NOT_POSSIBLE", "BLOCKED", "BUSY", "NO_PARTNER", "TOO_LARGE", "RECENT_LOGIN_REQUIRED", "?")
        for (code in others) {
            assertEquals(true, response(code, retryAfterSeconds = 5).toDomainResult() is DomainResult.Failure, code)
        }
    }
}
