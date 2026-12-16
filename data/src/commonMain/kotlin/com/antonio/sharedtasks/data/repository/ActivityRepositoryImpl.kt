package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.repository.ActivityRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.ActivityPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class ActivityRepositoryImpl(
    private val source: TaskSource,
    private val households: HouseholdIdProvider,
) : ActivityRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeActivity(taskId: String): Flow<List<ActivityEntry>> =
        households.observeHouseholdId().flatMapLatest { householdId ->
            if (householdId == null) {
                flowOf(emptyList())
            } else {
                source.observeActivity(householdId, taskId).map { docs ->
                    ActivityPolicy.chronological(
                        docs.mapNotNull { (it.data.toDomain(it.id) as? DomainResult.Success)?.value },
                    )
                }
            }
        }
}
