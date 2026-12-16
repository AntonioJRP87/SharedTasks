package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.result.DomainResult

object ResponsiblePolicy {

    /**
     * Who can be responsible: a member of the household, or both only when the household has two people.
     * Before linking, the only possible responsible is the person themselves.
     */
    fun validate(responsible: Responsible, household: Household): DomainResult<Unit> {
        val allowed = when (responsible) {
            is Responsible.Person -> responsible.id in household.members
            Responsible.Both -> household.members.size == 2
        }
        return if (allowed) DomainResult.Success(Unit) else DomainResult.Failure(DomainError.ResponsibleNotAllowed)
    }
}
