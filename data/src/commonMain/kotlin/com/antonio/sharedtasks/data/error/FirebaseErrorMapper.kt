package com.antonio.sharedtasks.data.error

import com.antonio.sharedtasks.domain.error.DomainError
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode

/**
 * Traduce una excepción de Firebase a un [DomainError].
 *
 * Solo se mapean los errores que la app ya necesita; el resto cae en [DomainError.Unknown].
 * Se amplía a medida que las pantallas lo pidan (Auth todavía no se usa).
 */
fun Throwable.toDomainError(): DomainError = when (this) {
    is FirebaseFirestoreException -> when (code) {
        FirestoreExceptionCode.UNAVAILABLE,
        FirestoreExceptionCode.DEADLINE_EXCEEDED -> DomainError.NoConnection
        FirestoreExceptionCode.UNAUTHENTICATED -> DomainError.Unauthenticated
        FirestoreExceptionCode.PERMISSION_DENIED -> DomainError.PermissionDenied
        FirestoreExceptionCode.NOT_FOUND -> DomainError.NotFound
        else -> DomainError.Unknown(message)
    }
    else -> DomainError.Unknown(message)
}
