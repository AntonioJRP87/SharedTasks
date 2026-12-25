package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.LocalDataCleaner
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.domain.household.LocalDataPolicy
import com.antonio.sharedtasks.domain.household.PairingEvent
import com.antonio.sharedtasks.domain.household.PairingEvents
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * What the phone does when the household of its person changes because of a pair operation: tells them about the
 * changes they had not sent, which the server rejects (FR-31), and forgets the data of someone they no longer share a
 * household with (FR-32). Nothing is detected without news from the server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HouseholdChangeHandler(
    private val households: HouseholdSource,
    private val tasks: TaskSource,
    private val cleaner: LocalDataCleaner,
    private val currentUser: CurrentUser,
) : PairingEvents {

    /** A household as it is now, or null if the person has none, and whether it has changes not sent yet. */
    private data class Seen(val household: Household?, val unsent: Boolean)

    // Kept until someone collects it: the screen may not be there when the change arrives.
    private val pending = Channel<PairingEvent>(Channel.BUFFERED)
    override val events: Flow<PairingEvent> = pending.receiveAsFlow()

    private var last = Seen(null, unsent = false)

    /** Watches for as long as it is not cancelled. */
    suspend fun run() {
        val me = currentUser.id
        while (true) {
            // `first` closes every listener before returning: clearing shuts Firestore down, so they are opened again.
            observe(me.value).first { seen -> changedEnoughToClear(seen, me) }
            cleaner.clear()
        }
    }

    private fun observe(uid: String): Flow<Seen> =
        households.observeHouseholdId(uid).distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(Seen(null, unsent = false)) else observeHousehold(id)
        }

    // The old household stops being readable once the pointer moves: what was last seen of it is what counts.
    private fun observeHousehold(id: String): Flow<Seen> =
        households.observeHousehold(id)
            .mapNotNull { dto -> (dto?.toDomain(id) as? DomainResult.Success)?.value }
            .catch { }
            .flatMapLatest { household ->
                tasks.observeTasks(id)
                    .map { docs -> Seen(household, unsent = docs.any { it.hasPendingWrites }) }
                    .catch { }
            }

    private suspend fun changedEnoughToClear(seen: Seen, me: PersonId): Boolean {
        val previous = last
        last = seen
        val before = previous.household ?: return false
        if (before.id == seen.household?.id) return false
        if (previous.unsent) pending.send(PairingEvent.ChangesDiscarded)
        return LocalDataPolicy.shouldClearLocalData(before, seen.household, me)
    }
}
