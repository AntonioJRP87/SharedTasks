package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.InviteCodeRequest
import com.antonio.sharedtasks.data.dto.LinkRequest
import com.antonio.sharedtasks.data.dto.PairingRequest
import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.domain.model.RequestId
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.functions.FirebaseFunctions
import dev.gitlive.firebase.functions.functions
import kotlin.time.Duration.Companion.seconds

/** Calls the functions of `functions/src/index.ts`. The session travels with the call: the server takes the person from it. */
class FunctionsPairingSource(
    private val functions: FirebaseFunctions = Firebase.functions(REGION),
) : PairingSource {

    override suspend fun ensureHousehold(requestId: RequestId): PairingResponse =
        call("ensureHousehold", PairingRequest(requestId.value))

    override suspend fun inviteCode(requestId: RequestId, regenerate: Boolean): PairingResponse =
        call("inviteCode", InviteCodeRequest(requestId.value, regenerate))

    override suspend fun link(requestId: RequestId, code: String): PairingResponse =
        call("link", LinkRequest(requestId.value, code))

    override suspend fun unlink(requestId: RequestId): PairingResponse =
        call("unlink", PairingRequest(requestId.value))

    override suspend fun deleteAccount(requestId: RequestId): PairingResponse =
        call("deleteAccount", PairingRequest(requestId.value))

    private suspend inline fun <reified T> call(name: String, request: T): PairingResponse =
        functions.httpsCallable(name, TIMEOUT).invoke(request).data()

    companion object {
        /** The region the functions are deployed to: keep it equal to `region` in `functions/src/index.ts`. */
        const val REGION = "europe-west1"

        /** The server takes 10 seconds or less (NFR-1); after this the retry with the same id finds it done or busy. */
        private val TIMEOUT = 30.seconds
    }
}
