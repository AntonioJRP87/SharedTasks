package com.antonio.sharedtasks.domain.household

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InviteCodesTest {

    // normalize (FR-7)

    @Test
    fun lowercaseBecomesUppercase() {
        assertEquals("ABCD2345", InviteCodes.normalize("abcd2345"))
    }

    @Test
    fun dashesAreRemoved() {
        assertEquals("ABCD2345", InviteCodes.normalize("abcd-2345"))
        assertEquals("ABCD2345", InviteCodes.normalize("AB--CD-23-45"))
    }

    @Test
    fun spacesTabsAndNewlinesAreRemoved() {
        assertEquals("ABCD2345", InviteCodes.normalize("  ab cd\t23\n45 "))
    }

    @Test
    fun aCodeThatIsAlreadyNormalIsUnchanged() {
        assertEquals("ABCD2345", InviteCodes.normalize("ABCD2345"))
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals("", InviteCodes.normalize(" - "))
    }

    @Test
    fun otherCharactersAreKeptSoTheyFailTheShapeCheckInsteadOfBecomingAValidCode() {
        assertEquals("AB_D2345", InviteCodes.normalize("ab_d2345"))
    }

    // isWellFormed (FR-7)

    @Test
    fun eightCharactersOfTheAlphabetAreWellFormed() {
        assertTrue(InviteCodes.isWellFormed("ABCD2345"))
        assertTrue(InviteCodes.isWellFormed("ZZZZZZZZ"))
        assertTrue(InviteCodes.isWellFormed("99999999"))
    }

    @Test
    fun theAlphabetHasThirtyTwoCharactersWithoutTheOnesThatLookAlike() {
        assertEquals(32, InviteCodes.ALPHABET.length)
        assertEquals(32, InviteCodes.ALPHABET.toSet().size)
        for (confusing in "01OI") assertFalse(confusing in InviteCodes.ALPHABET, "$confusing")
        assertEquals("ABCDEFGHJKLMNPQRSTUVWXYZ23456789", InviteCodes.ALPHABET)
    }

    @Test
    fun theLengthIsEight() {
        assertEquals(8, InviteCodes.LENGTH)
        assertFalse(InviteCodes.isWellFormed("ABCD234"))
        assertFalse(InviteCodes.isWellFormed("ABCD23456"))
        assertFalse(InviteCodes.isWellFormed(""))
    }

    @Test
    fun charactersOutsideTheAlphabetAreNotWellFormed() {
        for (bad in listOf("ABCD0345", "ABCDO345", "ABCD1345", "ABCDI345")) assertFalse(InviteCodes.isWellFormed(bad), bad)
    }

    @Test
    fun lowercaseIsNotWellFormedUntilItIsNormalized() {
        assertFalse(InviteCodes.isWellFormed("abcd2345"))
        assertTrue(InviteCodes.isWellFormed(InviteCodes.normalize("abcd2345")))
    }

    @Test
    fun dashesAndSpacesAreNotWellFormedUntilTheyAreNormalized() {
        assertFalse(InviteCodes.isWellFormed("ABCD-2345"))
        assertFalse(InviteCodes.isWellFormed("ABCD 2345"))
        assertTrue(InviteCodes.isWellFormed(InviteCodes.normalize("ABCD-2345")))
    }

    @Test
    fun theSixCharacterExampleOfTheDesignIsNotWellFormed() {
        assertFalse(InviteCodes.isWellFormed("ABC123"))
        assertFalse(InviteCodes.isWellFormed(InviteCodes.normalize("ABC-123")))
    }
}
