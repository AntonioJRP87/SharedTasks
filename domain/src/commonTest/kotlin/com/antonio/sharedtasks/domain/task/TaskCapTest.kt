package com.antonio.sharedtasks.domain.task

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskCapTest {

    @Test
    fun theLimitIsFiveHundred() {
        assertEquals(500, TaskCap.MAX_TASKS_PER_HOUSEHOLD)
    }

    @Test
    fun withFourHundredNinetyNineOneMoreCanBeAdded() {
        assertTrue(TaskCap.canAdd(visibleCount = 499))
    }

    @Test
    fun withFiveHundredNoMoreCanBeAdded() {
        assertFalse(TaskCap.canAdd(visibleCount = 500))
    }

    @Test
    fun withMoreThanFiveHundredNoMoreCanBeAdded() {
        assertFalse(TaskCap.canAdd(visibleCount = 501))
    }

    @Test
    fun anEmptyHouseholdCanAdd() {
        assertTrue(TaskCap.canAdd(visibleCount = 0))
    }
}
