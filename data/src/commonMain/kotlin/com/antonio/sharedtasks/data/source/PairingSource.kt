package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.domain.model.RequestId

/**
 * The operations of the pair that run on the server (spec 006). Each takes the [RequestId] of the attempt and answers
 * what the server answered, as it came: turning it into a result is the job of `toDomainResult`. A call that could not
 * be made or failed as a call (no network, no session) throws; `toDomainError` turns it into the error.
 */
interface PairingSource {
    suspend fun ensureHousehold(requestId: RequestId): PairingResponse
    suspend fun inviteCode(requestId: RequestId, regenerate: Boolean): PairingResponse
    suspend fun link(requestId: RequestId, code: String): PairingResponse
    suspend fun unlink(requestId: RequestId): PairingResponse
    suspend fun deleteAccount(requestId: RequestId): PairingResponse
}
