package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakeHouseholdSource
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.domain.model.PersonId
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class HouseholdIdProviderImplTest {

    private val households = FakeHouseholdSource()
    private val provider = HouseholdIdProviderImpl(households, FakeCurrentUser(PersonId("ana")))

    @Test
    fun emitsThePointerOfThePersonAndItsChanges() = runTest {
        val seen = coroutineScope {
            val collected = async { provider.observeHouseholdId().take(3).toList() }
            repeat(10) { yield() }
            households.point("ana", "h1")
            repeat(10) { yield() }
            households.point("bea", "other")
            repeat(10) { yield() }
            households.point("ana", "h2")
            collected.await()
        }

        assertEquals(listOf(null, "h1", "h2"), seen)
    }
}
