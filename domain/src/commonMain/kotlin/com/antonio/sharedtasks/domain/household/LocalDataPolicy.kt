package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId

/** When the data downloaded to the phone must be deleted (spec 006, FR-32). */
object LocalDataPolicy {

    /**
     * True when the person no longer shares a household with someone they shared one with: they unlinked, or the
     * other person deleted their account. Then the phone must forget the other person's data.
     * Linking never clears anything (there was nobody else before), and without a previous household there is
     * nothing downloaded to forget.
     */
    fun shouldClearLocalData(previous: Household?, current: Household?, me: PersonId): Boolean {
        val others = previous?.members.orEmpty().filter { it != me }
        if (others.isEmpty()) return false
        return current == null || others.none { it in current.members }
    }
}
