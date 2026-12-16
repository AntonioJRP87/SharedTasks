package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.DoneInfo
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.result.DomainResult

/** A task with its activity. */
data class TaskRecord(
    val task: Task,
    val activity: List<ActivityEntry> = emptyList(),
)

/** A household with all its tasks: what linking, unlinking and deleting an account move around. */
data class HouseholdContent(
    val household: Household,
    val tasks: List<TaskRecord> = emptyList(),
)

/**
 * The rules of linking, unlinking and deleting an account, as pure functions over [HouseholdContent].
 * The server follows them (spec 006); the fake of the tests applies them as the specification.
 * Every failure is `LinkNotPossible`, so the reason is never revealed.
 */
object LinkPolicy {
    private val notPossible = DomainResult.Failure(DomainError.LinkNotPossible)

    /** One household of two with the tasks of both, each keeping its responsible and its activity (FR-9, FR-11). */
    fun link(
        ownerHome: HouseholdContent,
        requesterHome: HouseholdContent,
        newHouseholdId: String,
    ): DomainResult<HouseholdContent> {
        val owners = ownerHome.household.members
        val requesters = requesterHome.household.members
        if (owners.size != 1 || requesters.size != 1 || owners == requesters) return notPossible
        return DomainResult.Success(
            HouseholdContent(
                household = Household(newHouseholdId, owners + requesters),
                tasks = ownerHome.tasks + requesterHome.tasks,
            ),
        )
    }

    /**
     * Each person keeps the tasks they are responsible for, and gets a copy of the tasks of both with
     * themselves as the only responsible, with their history and activity (FR-12).
     */
    fun unlink(
        content: HouseholdContent,
        newHouseholdId: (PersonId) -> String,
    ): DomainResult<Map<PersonId, HouseholdContent>> {
        val members = content.household.members
        if (members.size != 2) return notPossible
        return DomainResult.Success(
            members.associateWith { person ->
                HouseholdContent(
                    Household(newHouseholdId(person), listOf(person)),
                    content.tasks.keptBy(person),
                )
            },
        )
    }

    /**
     * What the partner keeps when [leaving] deletes their account: their own tasks and a copy of those of both.
     * Nothing that identifies the person who left is kept (FR-40, FR-41). Null if nobody is left.
     */
    fun afterAccountDeleted(
        content: HouseholdContent,
        leaving: PersonId,
        newHouseholdId: String,
    ): DomainResult<HouseholdContent?> {
        if (leaving !in content.household.members) return notPossible
        val partner = content.household.members.singleOrNull { it != leaving }
            ?: return DomainResult.Success(null)
        val kept = content.tasks.keptBy(partner).map { it.withoutPerson(leaving) }
        return DomainResult.Success(HouseholdContent(Household(newHouseholdId, listOf(partner)), kept))
    }

    private fun List<TaskRecord>.keptBy(person: PersonId): List<TaskRecord> = mapNotNull { record ->
        when (val responsible = record.task.responsible) {
            Responsible.Both -> record.copy(task = record.task.copy(responsible = Responsible.Person(person)))
            is Responsible.Person -> record.takeIf { responsible.id == person }
        }
    }

    private fun TaskRecord.withoutPerson(person: PersonId): TaskRecord {
        fun PersonId.clean() = if (this == person) PersonId.REMOVED else this
        return TaskRecord(
            task = task.copy(
                createdBy = task.createdBy.clean(),
                done = task.done?.let { DoneInfo(it.by.clean(), it.at) },
            ),
            activity = activity.map { entry ->
                entry.copy(
                    by = entry.by?.clean(),
                    detail = if (entry.detail == person.value) null else entry.detail,
                )
            },
        )
    }
}
