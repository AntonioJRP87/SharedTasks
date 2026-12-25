package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.domain.repository.CurrentUser
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Asks the server, never the cache, for the own pointer: no platform code and no permissions. Only "unavailable" or no
 * answer in time count as offline; any other failure is left for the operation itself to report.
 */
class FirestoreConnectivity(
    private val currentUser: CurrentUser,
    private val db: () -> FirebaseFirestore = { Firebase.firestore },
) : Connectivity {

    // Asked for each time: clearing the cache shuts the instance down (FirestoreLocalDataCleaner).
    private val firestore get() = db()

    override suspend fun isOnline(): Boolean = withTimeoutOrNull(TIMEOUT) {
        try {
            firestore.document(FirestorePaths.membership(currentUser.id.value)).get(Source.SERVER)
            true
        } catch (e: FirebaseFirestoreException) {
            e.code != FirestoreExceptionCode.UNAVAILABLE
        }
    } ?: false

    private companion object {
        val TIMEOUT = 5.seconds
    }
}
