package com.antonio.sharedtasks.data.source

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.firestore

/**
 * Firestore cannot delete single documents from its cache, so the whole cache goes (D-2): what belongs to the person is
 * downloaded again and unsent changes, which the server would reject, are lost (FR-31).
 *
 * Every listener of the old instance stops for good, and everyone has to ask [db] for the instance again.
 */
class FirestoreLocalDataCleaner(
    private val db: () -> FirebaseFirestore = { Firebase.firestore },
) : LocalDataCleaner {

    override suspend fun clear() {
        val old = db()
        old.terminate()
        old.clearPersistence()
    }
}
