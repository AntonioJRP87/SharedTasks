package com.antonio.sharedtasks.data.fake

import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeHouseholdIdProvider(initial: String? = "h1") : HouseholdIdProvider {
    val current = MutableStateFlow(initial)
    override fun observeHouseholdId(): Flow<String?> = current
}
