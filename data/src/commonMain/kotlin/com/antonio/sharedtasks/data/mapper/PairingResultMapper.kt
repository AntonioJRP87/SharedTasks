package com.antonio.sharedtasks.data.mapper

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.result.DomainResult

/**
 * The answer of a pair function as a [DomainResult]: only DONE is a success; every other result becomes its
 * [DomainError] (spec 006, FR-3). An answer the app does not know, or a BLOCKED without the seconds to wait, is an
 * [DomainError.Unknown] that says so: it is better than inventing a result.
 */
fun PairingResponse.toDomainResult(): DomainResult<PairingResponse> = when (result) {
    "DONE" -> DomainResult.Success(this)

    "NOT_POSSIBLE" -> DomainResult.Failure(DomainError.LinkNotPossible)

    "BLOCKED" -> when (val seconds = retryAfterSeconds) {
        null -> DomainResult.Failure(DomainError.Unknown("blocked without seconds"))
        else -> DomainResult.Failure(DomainError.Blocked(maxOf(1, seconds)))
    }

    "BUSY" -> DomainResult.Failure(DomainError.Busy)

    "NO_PARTNER" -> DomainResult.Failure(DomainError.NoPartner)

    "TOO_LARGE" -> DomainResult.Failure(DomainError.HouseholdTooLarge)

    "RECENT_LOGIN_REQUIRED" -> DomainResult.Failure(DomainError.RecentLoginRequired)

    else -> DomainResult.Failure(DomainError.Unknown("unexpected result: $result"))
}
