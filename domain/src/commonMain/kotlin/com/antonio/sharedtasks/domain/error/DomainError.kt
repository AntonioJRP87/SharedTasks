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
    data class Unknown(val message: String? = null) : DomainError
}