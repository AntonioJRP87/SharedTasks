package com.antonio.sharedtasks.domain.fake

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.household.HouseholdContent
import com.antonio.sharedtasks.domain.household.InviteCodes
import com.antonio.sharedtasks.domain.household.LinkPolicy
import com.antonio.sharedtasks.domain.household.TaskRecord
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.TaskCap
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The state of the "server" shared by the fakes of every person: households, who belongs to which one, the invite
 * codes and the counters of failed attempts. It applies [LinkPolicy] and, like the real one (spec 006), it:
 * - blocks a person after 5 failed attempts and a typed text after 20, for 15 minutes (FR-17 to FR-20);
 * - answers `Busy` while another operation holds one of the people involved (FR-36, see [holdLock]);
 * - answers a repeated request id with the first answer, without doing anything again (FR-4, FR-35);
 * - refuses a household that would pass the limit of tasks (FR-13) and a deletion without a recent login (FR-25);
 * - changes nothing when an operation fails.
 */
class FakePairingBackend(var now: Instant) {
    var online = true

    private data class Invite(val owner: PersonId, val expiresAt: Instant)
    private data class Counter(var failures: Int = 0, var blockedUntil: Instant? = null)

    private val households = mutableMapOf<String, HouseholdContent>()
    private val membership = mutableMapOf<PersonId, String>()
    private val invites = mutableMapOf<String, Invite>()
    private val accountAttempts = mutableMapOf<PersonId, Counter>()
    private val codeAttempts = mutableMapOf<String, Counter>()
    private val loggedInAt = mutableMapOf<PersonId, Instant>()
    private val busy = mutableSetOf<PersonId>()
    private val finished = mutableMapOf<Triple<PersonId, String, RequestId>, DomainResult<*>>()
    private var counter = 0

    /** A person who has just signed in: a household of their own, with [tasks]. */
    fun addPerson(id: PersonId, tasks: List<TaskRecord> = emptyList()) {
        households[id.value] = HouseholdContent(Household(id.value, listOf(id)), tasks)
        membership[id] = id.value
        loggedInAt[id] = now
    }

    /** The person signs in again now: deleting the account counts as a recent login again (FR-25). */
    fun reauthenticate(person: PersonId) {
        loggedInAt[person] = now
    }

    /** Another operation of [person] is running: any operation that involves them answers `Busy` (FR-36). */
    fun holdLock(person: PersonId) {
        busy += person
    }

    fun releaseLock(person: PersonId) {
        busy -= person
    }

    fun contentOf(id: PersonId): HouseholdContent? = membership[id]?.let { households[it] }

    fun householdCount(): Int = households.size

    fun hasInviteCodeOf(id: PersonId): Boolean = invites.values.any { it.owner == id }

    /** Seconds a typed text stays blocked, whatever the way it was typed (FR-18), or 0. */
    fun codeBlockedSecondsLeft(text: String): Int = secondsLeft(codeAttempts[InviteCodes.normalize(text)])

    /** Failed attempts counted for a typed text (FR-18). */
    fun codeFailures(text: String): Int = codeAttempts[InviteCodes.normalize(text)]?.failures ?: 0

    /** The data that people see and that an operation that fails must not change (not the counters of attempts). */
    fun snapshot(): List<Any> = listOf(households.toMap(), membership.toMap(), invites.toMap())

    /** True if anything stored still points at [id]: a membership, an invite, a household, a task, a line or a counter. */
    fun mentions(id: PersonId): Boolean {
        val text = (snapshot() + accountAttempts.toMap()).joinToString { it.toString() }
        return text.contains(id.value)
    }

    fun inviteCode(me: PersonId): DomainResult<InviteCode> = withConnection {
        val existing = invites.entries.firstOrNull { it.value.owner == me && it.value.expiresAt > now }
        if (existing != null) return@withConnection success(InviteCode(existing.key, existing.value.expiresAt))
        newInvite(me)
    }

    fun regenerateInviteCode(me: PersonId, requestId: RequestId): DomainResult<InviteCode> = withConnection {
        once(me, "regenerate", requestId) {
            invites.entries.removeAll { it.value.owner == me }
            newInvite(me)
        }
    }

    fun link(me: PersonId, code: String, requestId: RequestId): DomainResult<Household> = withConnection {
        once(me, "link", requestId) {
            // blocked people are turned away before anything else, and the attempt is not counted (FR-19)
            val blockedFor = secondsLeft(accountAttempts[me])
            if (blockedFor > 0) return@once DomainResult.Failure(DomainError.Blocked(blockedFor))

            val text = InviteCodes.normalize(code)
            val codeBlocked = secondsLeft(codeAttempts[text]) > 0
            val invite = invites[text]
            if (isBusy(listOf(me, invite?.owner))) return@once DomainResult.Failure(DomainError.Busy)

            val mine = contentOf(me)
            val theirs = invite?.owner?.let { contentOf(it) }
            val alreadyLinked = (mine?.household?.members?.size ?: 0) > 1
            val possible = !codeBlocked &&
                invite != null && invite.expiresAt > now && invite.owner != me &&
                !alreadyLinked && mine?.household?.members?.size == 1 && theirs?.household?.members?.size == 1
            if (!possible || mine == null || theirs == null) {
                if (!alreadyLinked) recordFailure(me, text)
                return@once DomainResult.Failure(DomainError.LinkNotPossible)
            }

            if (mine.visibleTasks() + theirs.visibleTasks() > TaskCap.MAX_TASKS_PER_HOUSEHOLD) {
                return@once DomainResult.Failure(DomainError.HouseholdTooLarge)
            }
            val linked = (LinkPolicy.link(theirs, mine, newId("couple")) as? DomainResult.Success)?.value
                ?: return@once DomainResult.Failure(DomainError.LinkNotPossible)

            households.remove(theirs.household.id)
            households.remove(mine.household.id)
            households[linked.household.id] = linked
            linked.household.members.forEach { membership[it] = linked.household.id }
            invites.entries.removeAll { it.value.owner == me || it.value.owner == invite!!.owner }
            accountAttempts.remove(me)
            success(linked.household)
        }
    }

    fun unlink(me: PersonId, requestId: RequestId): DomainResult<Household> = withConnection {
        once(me, "unlink", requestId) {
            val current = contentOf(me)
            if (current == null || current.household.members.size != 2) {
                return@once DomainResult.Failure(DomainError.NoPartner)
            }
            if (isBusy(current.household.members)) return@once DomainResult.Failure(DomainError.Busy)

            val split = when (val result = LinkPolicy.unlink(current) { newId(it.value) }) {
                is DomainResult.Success -> result.value
                is DomainResult.Failure -> return@once result
            }
            households.remove(current.household.id)
            split.forEach { (person, content) ->
                households[content.household.id] = content
                membership[person] = content.household.id
            }
            success(split.getValue(me).household)
        }
    }

    /**
     * Not kept for retries: a finished deletion leaves nothing to keep, so asking again is harmless and answers done,
     * the same as the real one (FR-33).
     */
    fun deleteAccount(me: PersonId, requestId: RequestId): DomainResult<Unit> = withConnection {
        val signedInAt = loggedInAt[me] ?: return@withConnection DomainResult.Failure(DomainError.Unauthenticated)
        if (now - signedInAt > RECENT_LOGIN) return@withConnection DomainResult.Failure(DomainError.RecentLoginRequired)

        val current = contentOf(me) ?: return@withConnection success(Unit) // already deleted
        if (isBusy(current.household.members)) return@withConnection DomainResult.Failure(DomainError.Busy)

        val partnerContent = when (val result = LinkPolicy.afterAccountDeleted(current, me, newId("after"))) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withConnection result
        }
        households.remove(current.household.id)
        membership.remove(me)
        invites.entries.removeAll { it.value.owner == me }
        accountAttempts.remove(me)
        finished.keys.removeAll { it.first == me }
        if (partnerContent != null) {
            households[partnerContent.household.id] = partnerContent
            membership[partnerContent.household.members.single()] = partnerContent.household.id
        }
        success(Unit)
    }

    private fun newInvite(me: PersonId): DomainResult<InviteCode> {
        val n = ++counter
        val code = "AAAAAA" + InviteCodes.ALPHABET[n / 32 % 32] + InviteCodes.ALPHABET[n % 32]
        val expiresAt = now + 24.hours
        invites[code] = Invite(me, expiresAt)
        return success(InviteCode(code, expiresAt))
    }

    private fun HouseholdContent.visibleTasks() = tasks.count { it.task.deletedAt == null }

    private fun isBusy(people: List<PersonId?>) = people.any { it != null && it in busy }

    private fun secondsLeft(counter: Counter?): Int {
        val until = counter?.blockedUntil ?: return 0
        val millis = (until - now).inWholeMilliseconds
        return if (millis > 0) ((millis + 999) / 1000).toInt() else 0
    }

    /** One more failure for the person and for the typed text; each counter follows the same rules (FR-19). */
    private fun recordFailure(me: PersonId, text: String) {
        afterFailure(accountAttempts.getOrPut(me) { Counter() }, ACCOUNT_FAILURE_LIMIT)
        afterFailure(codeAttempts.getOrPut(text) { Counter() }, CODE_FAILURE_LIMIT)
    }

    private fun afterFailure(counter: Counter, limit: Int) {
        val until = counter.blockedUntil
        if (until != null && until > now) return // a failure during a block neither counts nor extends it
        val failures = (if (until != null) 0 else counter.failures) + 1
        counter.failures = failures
        counter.blockedUntil = if (failures >= limit) now + BLOCK else null
    }

    /** Answers a repeated request with the first final answer; busy and blocked answers are not kept (FR-35, FR-36). */
    @Suppress("UNCHECKED_CAST")
    private fun <T> once(me: PersonId, kind: String, requestId: RequestId, block: () -> DomainResult<T>): DomainResult<T> {
        val key = Triple(me, kind, requestId)
        finished[key]?.let { return it as DomainResult<T> }
        val result = block()
        val final = result !is DomainResult.Failure ||
            (result.error != DomainError.Busy && result.error !is DomainError.Blocked)
        if (final) finished[key] = result
        return result
    }

    private fun newId(prefix: String) = "$prefix-${++counter}"

    private fun <T> success(value: T): DomainResult<T> = DomainResult.Success(value)

    private fun <T> withConnection(block: () -> DomainResult<T>): DomainResult<T> =
        if (online) block() else DomainResult.Failure(DomainError.NoConnection)

    private companion object {
        const val ACCOUNT_FAILURE_LIMIT = 5
        const val CODE_FAILURE_LIMIT = 20
        val BLOCK = 15.minutes
        val RECENT_LOGIN = 5.minutes
    }
}
