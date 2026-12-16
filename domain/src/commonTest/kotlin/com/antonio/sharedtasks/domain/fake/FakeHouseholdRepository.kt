package com.antonio.sharedtasks.domain.fake

import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.repository.HouseholdRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The household repository as one person [me] sees it, on top of a [FakePairingBackend] shared by everyone. */
class FakeHouseholdRepository(
    private val backend: FakePairingBackend,
    private val me: PersonId,
) : HouseholdRepository {

    override fun observeHousehold(): Flow<Household> = flowOf(checkNotNull(backend.contentOf(me)).household)

    override suspend fun getInviteCode(): DomainResult<InviteCode> = backend.inviteCode(me)

    override suspend fun regenerateInviteCode(): DomainResult<InviteCode> = backend.regenerateInviteCode(me)

    override suspend fun link(code: String): DomainResult<Household> = backend.link(me, code)

    override suspend fun unlink(): DomainResult<Household> = backend.unlink(me)

    override suspend fun deleteAccount(): DomainResult<Unit> = backend.deleteAccount(me)
}
