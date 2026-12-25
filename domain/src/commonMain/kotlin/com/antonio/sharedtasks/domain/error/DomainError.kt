package com.antonio.sharedtasks.domain.error

sealed interface DomainError {
    data object NoConnection : DomainError
    data object Timeout : DomainError
    data object Unauthenticated : DomainError
    data object PermissionDenied : DomainError
    data object NotFound : DomainError
    data object TitleBlank : DomainError
    data object TitleTooLong : DomainError
    data object NameTooLong : DomainError
    data object DeadlineInPast : DomainError
    data object DeadlineOutOfRange : DomainError

    /** One error for every reason a link fails, so the code owner is never revealed. */
    data object LinkNotPossible : DomainError
    data object UndoNotPossible : DomainError

    /** The responsible is not allowed: a person outside the household, or both before having a partner. */
    data object ResponsibleNotAllowed : DomainError

    // What the server answers to the pair operations besides "done" and "not possible" (spec 006, FR-3).

    /** Too many failed attempts: nothing is tried until [retryAfterSeconds] have passed. */
    data class Blocked(val retryAfterSeconds: Int) : DomainError

    /** Another operation of the same people is running: ask again in a moment. */
    data object Busy : DomainError

    /** Unlinking without a partner. */
    data object NoPartner : DomainError

    /** The household would pass the limit of tasks once linked (see `TaskCap`). */
    data object HouseholdTooLarge : DomainError

    /** Deleting the account needs a login from the last few minutes. */
    data object RecentLoginRequired : DomainError

    data class Unknown(val message: String? = null) : DomainError
}
