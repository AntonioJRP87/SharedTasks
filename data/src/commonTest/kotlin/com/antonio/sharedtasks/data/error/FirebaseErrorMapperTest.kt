package com.antonio.sharedtasks.data.error

import com.antonio.sharedtasks.domain.error.DomainError
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import kotlin.test.Test
import kotlin.test.assertEquals

class FirebaseErrorMapperTest {

    private fun firestore(code: FirestoreExceptionCode) =
        FirebaseFirestoreException("boom", code)

    @Test
    fun unavailableAndDeadlineExceededMapToNoConnection() {
        assertEquals(DomainError.NoConnection, firestore(FirestoreExceptionCode.UNAVAILABLE).toDomainError())
        assertEquals(DomainError.NoConnection, firestore(FirestoreExceptionCode.DEADLINE_EXCEEDED).toDomainError())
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
        assertEquals(DomainError.Unknown("fallo"), IllegalStateException("fallo").toDomainError())
    }
}
