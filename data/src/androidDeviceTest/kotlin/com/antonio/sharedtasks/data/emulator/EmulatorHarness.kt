package com.antonio.sharedtasks.data.emulator

import androidx.test.platform.app.InstrumentationRegistry
import com.antonio.sharedtasks.data.repository.TaskRepositoryImpl
import com.antonio.sharedtasks.data.source.FirestoreTaskSource
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.domain.model.PersonId
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.initialize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal harness for spec 005 / T12: two clients of the same couple (two Firebase apps, each with its own
 * anonymous account) talking to the Firebase emulators, using the real `FirestoreTaskSource` and
 * `TaskRepositoryImpl`. Fake data only, project `demo-sharedtasks`. Run it with `scripts/run-emulator-tests.sh`.
 */
object EmulatorHarness {
    const val HOST = "10.0.2.2" // the host machine as seen from the Android emulator
    const val FIRESTORE_PORT = 8080
    const val AUTH_PORT = 9099
    const val PROJECT = "demo-sharedtasks"
    const val HOUSEHOLD = "h1"

    class Client(val name: String, val uid: String, val firestore: FirebaseFirestore) {
        val person = PersonId(uid)
        val repository = TaskRepositoryImpl(FirestoreTaskSource({ firestore }), ConstantHousehold(HOUSEHOLD))
        fun goOffline() = runBlocking { firestore.disableNetwork() }
        fun goOnline() = runBlocking { firestore.enableNetwork() }
    }

    private class ConstantHousehold(private val id: String) : HouseholdIdProvider {
        override fun observeHouseholdId(): Flow<String?> = flowOf(id)
    }

    // Each app is created once per process; if that fails, every test reports the first error.
    private val anaResult: Result<Client> by lazy { runCatching { client("ana") } }
    private val benResult: Result<Client> by lazy { runCatching { client("ben") } }
    val ana: Client get() = anaResult.getOrThrow()
    val ben: Client get() = benResult.getOrThrow()

    private fun client(name: String): Client = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val options = FirebaseOptions(applicationId = "1:1:android:$name", apiKey = "fake-key", projectId = PROJECT)
        val app = Firebase.initialize(context, options, name)
        val auth = Firebase.auth(app)
        auth.useEmulator(HOST, AUTH_PORT)
        val firestore = Firebase.firestore(app)
        firestore.useEmulator(HOST, FIRESTORE_PORT)
        val uid = try {
            auth.signInAnonymously().user!!.uid
        } catch (e: Throwable) {
            val probe = runCatching { (URL("http://$HOST:$AUTH_PORT/").openConnection() as HttpURLConnection).responseCode }
            throw IllegalStateException("sign-in failed; probe=$probe cause=${e.cause}", e)
        }
        Client(name, uid, firestore)
    }

    /** Makes both people members of one household (what the server will do in spec 006). */
    fun seedHousehold() {
        for (c in listOf(ana, ben)) {
            put("memberships/${c.uid}", """{"fields":{"householdId":{"stringValue":"$HOUSEHOLD"}}}""")
        }
        put(
            "households/$HOUSEHOLD",
            """{"fields":{"members":{"arrayValue":{"values":[{"stringValue":"${ana.uid}"},{"stringValue":"${ben.uid}"}]}}}}""",
        )
        put("households/$HOUSEHOLD/meta/count", """{"fields":{"visible":{"integerValue":"0"}}}""")
    }

    // Writes with the emulator's "owner" token, which skips the security rules (only to prepare data).
    internal fun put(path: String, json: String) {
        val url = URL("http://$HOST:$FIRESTORE_PORT/v1/projects/$PROJECT/databases/(default)/documents/$path")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "PATCH"
            connection.setRequestProperty("Authorization", "Bearer owner")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.outputStream.use { it.write(json.toByteArray()) }
            check(connection.responseCode in 200..299) { "Seeding $path failed: ${connection.responseCode}" }
        } finally {
            connection.disconnect()
        }
    }
}
