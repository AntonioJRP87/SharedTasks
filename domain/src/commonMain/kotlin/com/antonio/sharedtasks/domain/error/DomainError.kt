package com.antonio.sharedtasks.domain.error

sealed interface DomainError {
    data object NoConnection : DomainError
    data object Timeout : DomainError
    data object Unauthenticated : DomainError
    data object PermissionDenied : DomainError
    data object NotFound : DomainError
    data class Unknown(val message: String? = null) : DomainError
}