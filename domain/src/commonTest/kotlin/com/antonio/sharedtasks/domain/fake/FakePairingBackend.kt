package com.antonio.sharedtasks.domain.fake

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.household.HouseholdContent
import com.antonio.sharedtasks.domain.household.LinkPolicy
import com.antonio.sharedtasks.domain.household.TaskRecord
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * The state of the "server" shared by the fakes of every person: households, who belongs to which one
 * and the invite codes. It applies [LinkPolicy] and, like the real one, changes nothing when an operation fails.
 */
class FakePairingBackend(var now: Instant) {
    var online = true

    private data class Invite(val owner: PersonId, val expiresAt: Instant)

    private val households = mutableMapOf<String, HouseholdContent>()
    private val membership = mutableMapOf<PersonId, String>()
    private val invites = mutableMapOf<String, Invite>()
    private var counter = 0

    /** A person who has just signed in: a household of their own, with [tasks]. */
    fun addPerson(id: PersonId, tasks: List<TaskRecord> = emptyList()) {
        households[id.value] = HouseholdContent(Household(id.value, listOf(id)), tasks)
        membership[id] = id.value
    }

    fun contentOf(id: PersonId): HouseholdContent? = membership[id]?.let { households[it] }

    fun householdCount(): Int = households.size

    fun hasInviteCodeOf(id: PersonId): Boolean = invites.values.any { it.owner == id }

    /** Everything that could be compared before and after an operation that must change nothing. */
    fun snapshot(): List<Any> = listOf(households.toMap(), membership.toMap(), invites.toMap())

    /** True if anything stored still points at [id]: a membership, an invite, a household, a task or a line. */
    fun mentions(id: PersonId): Boolean {
        val text = snapshot().joinToString { it.toString() }
        return text.contains(id.value)
    }

    fun inviteCode(me: PersonId): DomainResult<InviteCode> = withConnection {
        val existing = invites.entries.firstOrNull { it.value.owner == me && it.value.expiresAt > now }
        if (existing != null) return@withConnection success(InviteCode(existing.key, existing.value.expiresAt))
        newInvite(me)
    }

    fun regenerateInviteCode(me: PersonId): DomainResult<InviteCode> = withConnection {
        invites.entries.removeAll { it.value.owner == me }
        newInvite(me)
    }

    fun link(me: PersonId, code: String): DomainResult<Household> = withConnection {
        val failure = DomainResult.Failure(DomainError.LinkNotPossible)
        val invite = invites[code]?.takeIf { it.expiresAt > now } ?: return@withConnection failure
        val requesterHome = contentOf(me) ?: return@withConnection failure
        val ownerHome = contentOf(invite.owner) ?: return@withConnection failure
        val linked = (LinkPolicy.link(ownerHome, requesterHome, newId("couple")) as? DomainResult.Success)?.value
            ?: return@withConnection failure

        households.remove(ownerHome.household.id)
        households.remove(requesterHome.household.id)
        households[linked.household.id] = linked
        linked.household.members.forEach { membership[it] = linked.household.id }
        invites.entries.removeAll { it.value.owner == me || it.value.owner == invite.owner }
        success(linked.household)
    }

    fun unlink(me: PersonId): DomainResult<Household> = withConnection {
        val current = contentOf(me) ?: return@withConnection DomainResult.Failure(DomainError.LinkNotPossible)
        val split = when (val result = LinkPolicy.unlink(current) { newId(it.value) }) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withConnection result
        }
        households.remove(current.household.id)
        split.forEach { (person, content) ->
            households[content.household.id] = content
            membership[person] = content.household.id
        }
        success(split.getValue(me).household)
    }

    fun deleteAccount(me: PersonId): DomainResult<Unit> = withConnection {
        val current = contentOf(me) ?: return@withConnection DomainResult.Failure(DomainError.NotFound)
        val partnerContent = when (val result = LinkPolicy.afterAccountDeleted(current, me, newId("after"))) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withConnection result
        }
        households.remove(current.household.id)
        membership.remove(me)
        invites.entries.removeAll { it.value.owner == me }
        if (partnerContent != null) {
            households[partnerContent.household.id] = partnerContent
            membership[partnerContent.household.members.single()] = partnerContent.household.id
        }
        success(Unit)
    }

    private fun newInvite(me: PersonId): DomainResult<InviteCode> {
        val code = "CODE" + (++counter).toString().padStart(4, '0')
        val expiresAt = now + 24.hours
        invites[code] = Invite(me, expiresAt)
        return success(InviteCode(code, expiresAt))
    }

    private fun newId(prefix: String) = "$prefix-${++counter}"

    private fun <T> success(value: T): DomainResult<T> = DomainResult.Success(value)

    private fun <T> withConnection(block: () -> DomainResult<T>): DomainResult<T> =
        if (online) block() else DomainResult.Failure(DomainError.NoConnection)
}
