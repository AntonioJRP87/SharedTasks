package com.antonio.sharedtasks.domain.result

import com.antonio.sharedtasks.domain.error.DomainError

sealed interface DomainResult<out T> {
    data class Success<out T>(val value: T) : DomainResult<T>
    data class Failure(val error: DomainError) : DomainResult<Nothing>
}
