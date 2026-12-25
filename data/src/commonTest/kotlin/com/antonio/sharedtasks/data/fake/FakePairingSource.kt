package com.antonio.sharedtasks.data.fake

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.data.source.PairingSource
import com.antonio.sharedtasks.domain.model.RequestId

/** A [PairingSource] that answers what the test says and remembers what it was asked. */
class FakePairingSource : PairingSource {

    /** One call received: the operation, its request id and its argument (the code, or whether to regenerate). */
    data class Call(val operation: String, val requestId: RequestId, val argument: Any? = null)

    val calls = mutableListOf<Call>()

    /** What every call answers, unless [failure] is set. */
    var response: PairingResponse = PairingResponse("DONE", householdId = "household-1")

    /** When set, every call throws it, as a call that could not be made would. */
    var failure: Throwable? = null

    private fun answer(call: Call): PairingResponse {
        calls += call
        failure?.let { throw it }
        return response
    }

    override suspend fun ensureHousehold(requestId: RequestId) = answer(Call("ensureHousehold", requestId))
    override suspend fun inviteCode(requestId: RequestId, regenerate: Boolean) = answer(Call("inviteCode", requestId, regenerate))
    override suspend fun link(requestId: RequestId, code: String) = answer(Call("link", requestId, code))
    override suspend fun unlink(requestId: RequestId) = answer(Call("unlink", requestId))
    override suspend fun deleteAccount(requestId: RequestId) = answer(Call("deleteAccount", requestId))
}
