package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.error.toDomainError
import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.data.source.UserSource
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.PersonalData
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.repository.ExportRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.TaskList
import kotlinx.coroutines.flow.first

/**
 * Gathers what belongs to the current person (FR-39): profile, notification preferences, devices, invite code,
 * their household and the tasks of which they are the only responsible. Nothing of the partner is read.
 */
class ExportRepositoryImpl(
    private val users: UserSource,
    private val households: HouseholdSource,
    private val tasks: TaskSource,
    private val householdId: HouseholdIdProvider,
    private val currentUser: CurrentUser,
) : ExportRepository {

    override suspend fun collectMyData(): DomainResult<PersonalData> = try {
        val me = currentUser.id
        val id = householdId.observeHouseholdId().first() ?: return DomainResult.Failure(DomainError.NotFound)
        val household = households.getHousehold(id)?.toDomain(id) as? DomainResult.Success
            ?: return DomainResult.Failure(DomainError.NotFound)

        val profile = users.observeProfile(me.value).first()?.let { (it.data.toDomain(it.id) as? DomainResult.Success)?.value }
        val preferences = users.observePreferences(me.value).first()?.let { (it.data.toDomain() as? DomainResult.Success)?.value }
        val devices = users.listDevices(me.value).mapNotNull { (it.data.toDomain(it.id) as? DomainResult.Success)?.value }
        val invite = users.getInvite(me.value)?.let { (it.toDomain() as? DomainResult.Success)?.value }
        val mine = TaskList.visible(
            tasks.observeTasks(id).first().mapNotNull { (it.data.toDomain(it.id) as? DomainResult.Success)?.value },
        ).filter { it.responsible == Responsible.Person(me) }

        DomainResult.Success(PersonalData(profile, preferences, devices, invite, household.value, mine))
    } catch (e: Throwable) {
        DomainResult.Failure(e.toDomainError())
    }
}
