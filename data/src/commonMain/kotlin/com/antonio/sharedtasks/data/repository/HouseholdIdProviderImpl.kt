package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.domain.repository.CurrentUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Follows `memberships/{uid}`, which only the server moves. The person is read when collecting starts. */
class HouseholdIdProviderImpl(
    private val households: HouseholdSource,
    private val currentUser: CurrentUser,
) : HouseholdIdProvider {

    override fun observeHouseholdId(): Flow<String?> = flow {
        emitAll(households.observeHouseholdId(currentUser.id.value).distinctUntilChanged())
    }
}
