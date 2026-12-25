package com.antonio.sharedtasks.data.error

import com.antonio.sharedtasks.domain.error.DomainError
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.functions.FunctionsExceptionCode
import kotlin.test.Test
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FirebaseErrorMapperTest {

    private fun firestore(code: FirestoreExceptionCode) =
        FirebaseFirestoreException("boom", code)

    @Test
    fun unavailableMapsToNoConnection() {
        assertEquals(DomainError.NoConnection, firestore(FirestoreExceptionCode.UNAVAILABLE).toDomainError())
    }

    @Test
    fun deadlineExceededMapsToTimeout() {
        assertEquals(DomainError.Timeout, firestore(FirestoreExceptionCode.DEADLINE_EXCEEDED).toDomainError())
    }

    @Test
    fun unauthenticatedMapsToUnauthenticated() {
        assertEquals(DomainError.Unauthenticated, firestore(FirestoreExceptionCode.UNAUTHENTICATED).toDomainError())
    }

    @Test
    fun permissionDeniedMapsToPermissionDenied() {
        assertEquals(DomainError.PermissionDenied, firestore(FirestoreExceptionCode.PERMISSION_DENIED).toDomainError())
    }

    @Test
    fun notFoundMapsToNotFound() {
        assertEquals(DomainError.NotFound, firestore(FirestoreExceptionCode.NOT_FOUND).toDomainError())
    }

    @Test
    fun otherFirestoreCodesMapToUnknownKeepingMessage() {
        assertEquals(DomainError.Unknown("boom"), firestore(FirestoreExceptionCode.ABORTED).toDomainError())
    }

    @Test
    fun nonFirebaseExceptionMapsToUnknown() {
        assertEquals(DomainError.Unknown("failure"), IllegalStateException("failure").toDomainError())
    }

    @Test
    fun exceptionWithoutMessageMapsToUnknownWithNullMessage() {
        assertEquals(DomainError.Unknown(null), IllegalStateException().toDomainError())
    }

    @Test
    fun cancellationExceptionIsRethrown() {
        assertFailsWith<CancellationException> { CancellationException("cancelled").toDomainError() }
    }
}

/** The errors of a call to a function that are not an answer of the pair operation (spec 006, D-4). */
class FunctionsErrorMapperTest {

    @Test
    fun unavailableMapsToNoConnection() {
        assertEquals(DomainError.NoConnection, functionsError(FunctionsExceptionCode.UNAVAILABLE, "x"))
    }

    @Test
    fun deadlineExceededMapsToTimeout() {
        assertEquals(DomainError.Timeout, functionsError(FunctionsExceptionCode.DEADLINE_EXCEEDED, "x"))
    }

    @Test
    fun unauthenticatedMapsToUnauthenticated() {
        assertEquals(DomainError.Unauthenticated, functionsError(FunctionsExceptionCode.UNAUTHENTICATED, "x"))
    }

    @Test
    fun permissionDeniedMapsToPermissionDenied() {
        assertEquals(DomainError.PermissionDenied, functionsError(FunctionsExceptionCode.PERMISSION_DENIED, "x"))
    }

    @Test
    fun anythingElseKeepsItsMessageAsUnknown() {
        assertEquals(DomainError.Unknown("bad id"), functionsError(FunctionsExceptionCode.INVALID_ARGUMENT, "bad id"))
        assertEquals(DomainError.Unknown("oops"), functionsError(FunctionsExceptionCode.INTERNAL, "oops"))
    }
}
