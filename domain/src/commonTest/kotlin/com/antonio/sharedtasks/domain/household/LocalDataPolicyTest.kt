package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalDataPolicyTest {

    private val me = PersonId("me")

    private fun household(id: String, vararg members: String) = Household(id, members.map { PersonId(it) })

    private fun shouldClear(previous: Household?, current: Household?) =
        LocalDataPolicy.shouldClearLocalData(previous, current, me)

    @Test
    fun linkingDoesNotClearAnything() {
        assertFalse(shouldClear(household("mine", "me"), household("couple", "me", "ana")))
    }

    @Test
    fun unlinkingClearsThePartnersData() {
        assertTrue(shouldClear(household("couple", "me", "ana"), household("mine", "me")))
    }

    @Test
    fun thePartnerDeletingTheirAccountClearsTheirData() {
        // the server gives the person who stays a new household of one
        assertTrue(shouldClear(household("couple", "me", "ana"), household("after", "me")))
    }

    @Test
    fun noPreviousHouseholdMeansNothingToClear() {
        assertFalse(shouldClear(null, household("mine", "me")))
        assertFalse(shouldClear(null, household("couple", "me", "ana")))
        assertFalse(shouldClear(null, null))
    }

    @Test
    fun losingTheHouseholdAltogetherClearsThePartnersData() {
        assertTrue(shouldClear(household("couple", "me", "ana"), null))
    }

    @Test
    fun beingAloneAndLosingTheHouseholdHasNoOneElsesDataToClear() {
        assertFalse(shouldClear(household("mine", "me"), null))
    }

    @Test
    fun stayingAloneChangesNothing() {
        assertFalse(shouldClear(household("mine", "me"), household("other", "me")))
    }

    @Test
    fun anotherHouseholdWithTheSamePartnerKeepsTheirData() {
        assertFalse(shouldClear(household("couple", "me", "ana"), household("couple-2", "me", "ana")))
    }

    @Test
    fun linkingWithSomeoneElseAfterBeingLinkedClearsTheOldPartnersData() {
        assertTrue(shouldClear(household("couple", "me", "ana"), household("new-couple", "me", "ben")))
    }
}
