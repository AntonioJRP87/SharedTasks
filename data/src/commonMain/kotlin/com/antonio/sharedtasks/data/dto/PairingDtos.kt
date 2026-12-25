package com.antonio.sharedtasks.data.dto

import kotlinx.serialization.Serializable

// What the app sends to and gets from the pair functions (spec 006). The names are those of `functions/src`.

/** The request of the operations that only need to be told apart: `ensureHousehold`, `unlink`, `deleteAccount`. */
@Serializable
data class PairingRequest(val requestId: String)

@Serializable
data class InviteCodeRequest(val requestId: String, val regenerate: Boolean)

@Serializable
data class LinkRequest(val requestId: String, val code: String)

/**
 * What every function answers (FR-3). [result] is one of DONE, NOT_POSSIBLE, BLOCKED, BUSY, NO_PARTNER, TOO_LARGE or
 * RECENT_LOGIN_REQUIRED; it is kept as text so a new one added to the server does not break the app (see the mapper).
 */
@Serializable
data class PairingResponse(
    val result: String,
    val retryAfterSeconds: Int? = null,
    val householdId: String? = null,
    val inviteCode: String? = null,
    val inviteExpiresAt: String? = null,
)
