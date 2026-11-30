package com.antonio.sharedtasks.data.error

import com.antonio.sharedtasks.domain.error.DomainError
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import kotlin.coroutines.cancellation.CancellationException

/**
 * Translates a Firebase exception into a [DomainError].
 *
 * Only the errors the app already needs are mapped; anything else becomes [DomainError.Unknown].
 * It will be extended as screens require it (Auth is not used yet).
 *
 * A [CancellationException] is rethrown as is, so structured concurrency keeps working
 * when callers catch [Throwable] around suspending calls.
 */
fun Throwable.toDomainError(): DomainError = when (this) {
    is CancellationException -> throw this
    is FirebaseFirestoreException -> when (code) {
        FirestoreExceptionCode.UNAVAILABLE -> DomainError.NoConnection
        FirestoreExceptionCode.DEADLINE_EXCEEDED -> DomainError.Timeout
        FirestoreExceptionCode.UNAUTHENTICATED -> DomainError.Unauthenticated
        FirestoreExceptionCode.PERMISSION_DENIED -> DomainError.PermissionDenied
        FirestoreExceptionCode.NOT_FOUND -> DomainError.NotFound
        else -> DomainError.Unknown(message)
    }
    else -> DomainError.Unknown(message)
}
