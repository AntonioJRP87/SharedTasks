package com.antonio.sharedtasks.data.emulator

import androidx.test.platform.app.InstrumentationRegistry
import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.TaskDto
import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.repository.HouseholdRepositoryImpl
import com.antonio.sharedtasks.data.source.FirestoreConnectivity
import com.antonio.sharedtasks.data.source.FirestoreHouseholdSource
import com.antonio.sharedtasks.data.source.FirestorePaths
import com.antonio.sharedtasks.data.source.FirestoreTaskSource
import com.antonio.sharedtasks.data.source.FunctionsPairingSource
import com.antonio.sharedtasks.domain.household.HouseholdContent
import com.antonio.sharedtasks.domain.household.TaskRecord
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.functions.functions
import dev.gitlive.firebase.initialize
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val FUNCTIONS_PORT = 5001

/** One person with their own Firebase app, talking to the emulators through the real classes of `data`. */
class Person(name: String) {
    private val app: FirebaseApp = run {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val options = FirebaseOptions(
            // The functions SDK refuses a key or an app id that does not look real. These are made up.
            applicationId = "1:123456789012:android:0123456789abcdef",
            apiKey = "A00000000000000000000000000000000000000",
            projectId = EmulatorHarness.PROJECT,
            gcmSenderId = "123456789012",
        )
        Firebase.initialize(context, options, "$name-${System.nanoTime()}")
    }
    private var configured: FirebaseFirestore? = null

    val db: () -> FirebaseFirestore = {
        Firebase.firestore(app).also {
            if (it != configured) {
                it.useEmulator(EmulatorHarness.HOST, EmulatorHarness.FIRESTORE_PORT)
                configured = it
            }
        }
    }

    lateinit var uid: String
        private set

    val id get() = PersonId(uid)

    private val currentUser = object : CurrentUser {
        override val id get() = this@Person.id
    }

    val households = FirestoreHouseholdSource(db)
    val tasks = FirestoreTaskSource(db)

    val repository by lazy {
        val functions = Firebase.functions(app, FunctionsPairingSource.REGION)
        functions.useEmulator(EmulatorHarness.HOST, FUNCTIONS_PORT)
        HouseholdRepositoryImpl(FunctionsPairingSource(functions), households, currentUser, FirestoreConnectivity(currentUser, db))
    }

    val user: CurrentUser get() = currentUser

    suspend fun signIn(): Person {
        val auth = Firebase.auth(app)
        auth.useEmulator(EmulatorHarness.HOST, EmulatorHarness.AUTH_PORT)
        uid = auth.signInAnonymously().user!!.uid
        return this
    }

    /** The household the server says this person is in. */
    suspend fun householdId(): String? {
        val doc = db().document(FirestorePaths.membership(uid)).get(Source.SERVER)
        return if (doc.exists) doc.get<String>("householdId") else null
    }

    /** What the server has in the household of this person, read with the mappers of the app. */
    suspend fun content(): HouseholdContent {
        val id = householdId()!!
        val members = db().document(FirestorePaths.household(id)).get(Source.SERVER).get<List<String>>("members")
        val records = db().collection(FirestorePaths.tasks(id)).get(Source.SERVER).documents.map { doc ->
            val task = (doc.data(TaskDto.serializer()).toDomain(doc.id) as DomainResult.Success).value
            val activity = db().collection(FirestorePaths.activity(id, doc.id)).get(Source.SERVER).documents.map {
                (it.data(ActivityDto.serializer()).toDomain(it.id) as DomainResult.Success).value
            }
            TaskRecord(task, activity)
        }
        return HouseholdContent(Household(id, members.map(::PersonId)), records).sorted()
    }

    suspend fun visibleCount(): Int =
        db().document("${FirestorePaths.household(householdId()!!)}/meta/count").get(Source.SERVER).get("visible")
}

/** Same order on both sides of a comparison: neither the server nor the policy promises one. */
fun HouseholdContent.sorted() = HouseholdContent(
    Household(household.id, household.members.sortedBy { it.value }),
    tasks.map { it.copy(activity = it.activity.sortedBy { line -> line.id }) }.sortedBy { it.task.id },
)

/** A task to put straight into the server, with [lines] lines of activity written by [creator]. */
data class Seed(
    val id: String,
    val responsible: String,
    val creator: String,
    val doneBy: String? = null,
    val deleted: Boolean = false,
    val lines: Int = 1,
)

/** Writes with the emulator's "owner" token, which skips the security rules (only to prepare data). */
object Server {
    private const val ROOT = "projects/${EmulatorHarness.PROJECT}/databases/(default)/documents"

    fun put(householdId: String, seeds: List<Seed>) {
        val writes = mutableListOf<JSONObject>()
        for (seed in seeds) {
            val path = FirestorePaths.task(householdId, seed.id)
            writes += write(
                path,
                mapOf(
                    "title" to text("Task ${seed.id} of ${seed.creator.take(4)}"),
                    "deadline" to map(mapOf("kind" to text("DAY"), "day" to text("2027-03-01"), "instant" to nothing())),
                    "responsible" to text(seed.responsible),
                    "repeat" to text("NONE"),
                    "status" to text(if (seed.doneBy == null) "PENDING" else "DONE"),
                    "createdBy" to text(seed.creator),
                    "createdAt" to time(),
                    "updatedAt" to time(),
                    "doneBy" to (seed.doneBy?.let(::text) ?: nothing()),
                    "doneAt" to (if (seed.doneBy == null) nothing() else time()),
                    "deletedAt" to (if (seed.deleted) time() else nothing()),
                ),
            )
            repeat(seed.lines) { line ->
                writes += write(
                    "$path/activity/${seed.id}-$line",
                    mapOf(
                        "kind" to text(if (line == 0) "CREATED" else "REASSIGNED"),
                        "by" to text(seed.creator),
                        "at" to time(),
                        "detail" to (if (line == 0) nothing() else text(seed.creator)),
                    ),
                )
            }
        }
        writes += write("${FirestorePaths.household(householdId)}/meta/count", mapOf("visible" to number(seeds.count { !it.deleted })))
        writes.chunked(400).forEach(::commit)
    }

    private fun text(value: String) = JSONObject().put("stringValue", value)
    private fun number(value: Int) = JSONObject().put("integerValue", value.toString())
    private fun time() = JSONObject().put("timestampValue", "2026-12-01T10:00:00Z")
    private fun nothing() = JSONObject().put("nullValue", JSONObject.NULL)
    private fun map(fields: Map<String, JSONObject>) = JSONObject().put("mapValue", JSONObject().put("fields", JSONObject(fields)))

    private fun write(path: String, fields: Map<String, JSONObject>) =
        JSONObject().put("update", JSONObject().put("name", "$ROOT/$path").put("fields", JSONObject(fields)))

    private fun commit(writes: List<JSONObject>) {
        val url = URL("http://${EmulatorHarness.HOST}:${EmulatorHarness.FIRESTORE_PORT}/v1/$ROOT:commit")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.setRequestProperty("Authorization", "Bearer owner")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.outputStream.use { it.write(JSONObject().put("writes", JSONArray(writes)).toString().toByteArray()) }
            check(connection.responseCode in 200..299) {
                "Seeding failed: ${connection.responseCode} ${connection.errorStream?.bufferedReader()?.readText()}"
            }
        } finally {
            connection.disconnect()
        }
    }
}
