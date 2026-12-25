package com.antonio.sharedtasks.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RequestIdTest {

    @Test
    fun keepsTheTextItWasGiven() {
        assertEquals("3f2a-91", RequestId("3f2a-91").value)
    }

    @Test
    fun emptyIsNotAllowed() {
        assertFailsWith<IllegalArgumentException> { RequestId("") }
    }

    @Test
    fun onlySpacesIsNotAllowed() {
        assertFailsWith<IllegalArgumentException> { RequestId("   ") }
    }

    @Test
    fun sameTextIsTheSameRequestSoARetryRepeatsIt() {
        assertEquals(RequestId("abc"), RequestId("abc"))
    }
}
