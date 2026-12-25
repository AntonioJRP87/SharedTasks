package com.antonio.sharedtasks.data.emulator

import androidx.test.platform.app.InstrumentationRegistry
import com.antonio.sharedtasks.data.source.FirestoreLocalDataCleaner
import com.antonio.sharedtasks.data.source.FirestorePaths
import com.antonio.sharedtasks.data.source.FirestoreTaskSource
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.data.source.TaskWrite
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.initialize
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** T18 (spec 006, FR-32): after clearing, the cache is empty and Firestore works again without restarting the app. */
class LocalDataCleanerOnEmulatorTest {

    private val household = "h-clear-${System.nanoTime()}"
    private val taskPath = FirestorePaths.task(household, "t1")

    private val app: FirebaseApp by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val options = FirebaseOptions(applicationId = "1:1:android:cleaner", apiKey = "fake-key", projectId = EmulatorHarness.PROJECT)
        Firebase.initialize(context, options, "cleaner-${System.nanoTime()}")
    }

    private var configured: FirebaseFirestore? = null

    // As in the app, whoever needs Firestore asks for it each time; a new instance has to be pointed to the emulator.
    private fun firestore(): FirebaseFirestore = Firebase.firestore(app).also {
        if (it != configured) {
            it.useEmulator(EmulatorHarness.HOST, EmulatorHarness.FIRESTORE_PORT)
            configured = it
        }
    }

    private fun seed(uid: String) {
        EmulatorHarness.put("memberships/$uid", """{"fields":{"householdId":{"stringValue":"$household"}}}""")
        // The rules read the counter when a task changes (cap of 500).
        EmulatorHarness.put("households/$household/meta/count", """{"fields":{"visible":{"integerValue":"1"}}}""")
        EmulatorHarness.put(
            taskPath,
            """{"fields":{"title":{"stringValue":"Partner's task"},"deadline":{"mapValue":{"fields":{"kind":{"stringValue":"DAY"},"day":{"stringValue":"2027-03-01"}}}},"responsible":{"stringValue":"partner"},"repeat":{"stringValue":"NONE"},"status":{"stringValue":"PENDING"},"createdBy":{"stringValue":"partner"},"createdAt":{"timestampValue":"2026-12-01T10:00:00Z"},"updatedAt":{"timestampValue":"2026-12-01T10:00:00Z"},"deletedAt":{"nullValue":null}}}""",
        )
    }

    private suspend fun cachedTitle(): String? = runCatching {
        firestore().document(taskPath).get(Source.CACHE).takeIf { it.exists }?.get<String>(TaskFields.TITLE)
    }.getOrNull()

    private suspend fun serverTitle(): String? = firestore().document(taskPath).get(Source.SERVER).get(TaskFields.TITLE)

    @Test
    fun clearingEmptiesTheCacheDropsUnsentChangesAndLeavesFirestoreUsable() = runBlocking {
        withTimeout(60.seconds) {
            val auth = Firebase.auth(app)
            auth.useEmulator(EmulatorHarness.HOST, EmulatorHarness.AUTH_PORT)
            seed(auth.signInAnonymously().user!!.uid)

            // Built once, before clearing, as Koin builds it.
            val source = FirestoreTaskSource(::firestore)
            assertEquals(1, source.observeTasks(household).first { it.isNotEmpty() }.size)
            assertEquals("Partner's task", cachedTitle())

            firestore().disableNetwork()
            val unsent = async(start = CoroutineStart.UNDISPATCHED) {
                runCatching { source.commit(household, listOf(TaskWrite.Update("t1", mapOf(TaskFields.TITLE to "Unsent")))) }
            }
            assertEquals("Unsent", cachedTitle())

            FirestoreLocalDataCleaner(::firestore).clear()
            unsent.cancel()

            assertEquals(null, cachedTitle())

            assertEquals("Partner's task", serverTitle())
            assertEquals(1, source.observeTasks(household).first { it.isNotEmpty() }.size)
            source.commit(household, listOf(TaskWrite.Update("t1", mapOf(TaskFields.TITLE to "Written after"))))
            firestore().waitForPendingWrites()
            assertTrue(serverTitle() == "Written after")
        }
    }
}
