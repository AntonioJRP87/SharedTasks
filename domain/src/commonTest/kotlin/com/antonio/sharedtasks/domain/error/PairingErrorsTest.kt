package com.antonio.sharedtasks.domain.error

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PairingErrorsTest {

    private val results: List<DomainError> = listOf(
        DomainError.Blocked(retryAfterSeconds = 600),
        DomainError.Busy,
        DomainError.NoPartner,
        DomainError.HouseholdTooLarge,
        DomainError.RecentLoginRequired,
    )

    @Test
    fun everyPairingResultIsADifferentError() {
        assertEquals(results.size, results.toSet().size)
    }

    @Test
    fun pairingResultsAreNotTheErrorsThatAlreadyExisted() {
        val existing = listOf(DomainError.LinkNotPossible, DomainError.NoConnection, DomainError.Unauthenticated, DomainError.Unknown())
        for (result in results) for (old in existing) assertNotEquals<DomainError>(old, result)
    }

    @Test
    fun blockedKeepsTheSecondsToWait() {
        assertEquals(90, DomainError.Blocked(retryAfterSeconds = 90).retryAfterSeconds)
    }

    @Test
    fun blockedWithDifferentWaitsAreDifferent() {
        assertNotEquals(DomainError.Blocked(30), DomainError.Blocked(31))
        assertEquals(DomainError.Blocked(30), DomainError.Blocked(30))
    }
}
