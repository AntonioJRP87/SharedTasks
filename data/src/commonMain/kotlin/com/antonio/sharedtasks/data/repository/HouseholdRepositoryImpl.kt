package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.dto.PairingResponse
import com.antonio.sharedtasks.data.error.toDomainError
import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.mapper.toDomainResult
import com.antonio.sharedtasks.data.source.Connectivity
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.PairingSource
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.repository.HouseholdRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The household is read from Firestore; everything that changes it is asked to the server (spec 006). Without a
 * connection nothing is sent (FR-34).
 */
@OptIn(ExperimentalUuidApi::class)
class HouseholdRepositoryImpl(
    private val pairing: PairingSource,
    private val households: HouseholdSource,
    private val currentUser: CurrentUser,
    private val connectivity: Connectivity,
    private val newId: () -> String = { Uuid.random().toString() },
) : HouseholdRepository {

    /**
     * A person who has never had a household here is given one (FR-5). One that disappears is not asked for again: that
     * is what deleting the account looks like.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeHousehold(): Flow<Household> = flow {
        var hadHousehold = false
        var asked = false
        emitAll(
            households.observeHouseholdId(currentUser.id.value)
                .onEach { id ->
                    if (id != null) {
                        hadHousehold = true
                    } else if (!hadHousehold && !asked) {
                        asked = send { pairing.ensureHousehold(RequestId(newId())) } is DomainResult.Success
                    }
                }
                .distinctUntilChanged()
                .flatMapLatest { id -> if (id == null) emptyFlow() else household(id) },
        )
    }

    // The old household stops being readable as soon as the pointer moves: that must not end the observation.
    private fun household(id: String): Flow<Household> = households.observeHousehold(id)
        .mapNotNull { dto -> (dto?.toDomain(id) as? DomainResult.Success)?.value }
        .catch { }

    override suspend fun getInviteCode(): DomainResult<InviteCode> =
        inviteCode(RequestId(newId()), regenerate = false)

    override suspend fun regenerateInviteCode(requestId: RequestId): DomainResult<InviteCode> =
        inviteCode(requestId, regenerate = true)

    override suspend fun link(code: String, requestId: RequestId): DomainResult<Household> =
        send { pairing.link(requestId, code) }.then(::readHousehold)

    override suspend fun unlink(requestId: RequestId): DomainResult<Household> =
        send { pairing.unlink(requestId) }.then(::readHousehold)

    override suspend fun deleteAccount(requestId: RequestId): DomainResult<Unit> =
        send { pairing.deleteAccount(requestId) }.then { DomainResult.Success(Unit) }

    private suspend fun inviteCode(requestId: RequestId, regenerate: Boolean): DomainResult<InviteCode> =
        send { pairing.inviteCode(requestId, regenerate) }.then { response ->
            val code = response.inviteCode
            val expiresAt = response.inviteExpiresAt?.let(Instant::parseOrNull)
            if (code == null || expiresAt == null) {
                DomainResult.Failure(DomainError.Unknown("invite code missing"))
            } else {
                DomainResult.Success(InviteCode(code, expiresAt))
            }
        }

    private suspend fun send(call: suspend () -> PairingResponse): DomainResult<PairingResponse> = attempt {
        if (connectivity.isOnline()) call().toDomainResult() else DomainResult.Failure(DomainError.NoConnection)
    }

    private suspend fun readHousehold(response: PairingResponse): DomainResult<Household> = attempt {
        val id = response.householdId
        val dto = id?.let { households.getHousehold(it) }
        if (id == null || dto == null) DomainResult.Failure(DomainError.NotFound) else dto.toDomain(id)
    }

    private suspend fun <T> attempt(block: suspend () -> DomainResult<T>): DomainResult<T> =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            DomainResult.Failure(e.toDomainError())
        }

    private suspend fun <T, R> DomainResult<T>.then(next: suspend (T) -> DomainResult<R>): DomainResult<R> = when (this) {
        is DomainResult.Success -> next(value)
        is DomainResult.Failure -> this
    }
}
