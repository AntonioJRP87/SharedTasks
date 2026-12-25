package com.antonio.sharedtasks.domain.household

import kotlinx.coroutines.flow.Flow

/** Something the person must be told because a pair operation changed their household (spec 006, FR-31). */
sealed interface PairingEvent {
    /**
     * Changes made on this phone and not sent yet could not be applied: the household they belonged to was replaced
     * by the operation of the pair, so the server rejects them. They are lost; the person is told.
     */
    data object ChangesDiscarded : PairingEvent
}

/** The events of pair operations for the screen to show. The data layer emits them (see `HouseholdChangeHandler`). */
interface PairingEvents {
    val events: Flow<PairingEvent>
}
