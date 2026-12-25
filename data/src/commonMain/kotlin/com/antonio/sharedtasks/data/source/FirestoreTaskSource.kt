package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.DeadlineDto
import com.antonio.sharedtasks.data.dto.TaskDto
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.CollectionReference
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Paths are in [FirestorePaths].
 * Documents are read with local estimates for pending server times, so a change made offline shows at once.
 */
class FirestoreTaskSource(private val db: () -> FirebaseFirestore = { Firebase.firestore }) : TaskSource {

    // Asked for each time: clearing the cache shuts the instance down (FirestoreLocalDataCleaner).
    private val firestore get() = db()

    private fun tasks(householdId: String): CollectionReference = firestore.collection(FirestorePaths.tasks(householdId))

    private fun task(householdId: String, taskId: String): DocumentReference = firestore.document(FirestorePaths.task(householdId, taskId))

    private fun activity(householdId: String, taskId: String): CollectionReference = firestore.collection(FirestorePaths.activity(householdId, taskId))

    override fun observeTasks(householdId: String): Flow<List<SourceDoc<TaskDto>>> =
        tasks(householdId).snapshots(includeMetadataChanges = true).map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                // A document that cannot be read is left out instead of breaking the whole list.
                runCatching {
                    val dto = doc.data(TaskDto.serializer(), ServerTimestampBehavior.ESTIMATE)
                    SourceDoc(doc.id, dto, doc.metadata.hasPendingWrites)
                }.getOrNull()
            }
        }

    override fun observeTask(householdId: String, taskId: String): Flow<SourceDoc<TaskDto>?> =
        task(householdId, taskId).snapshots(includeMetadataChanges = true).map { doc ->
            if (!doc.exists) {
                null
            } else {
                runCatching {
                    val dto = doc.data(TaskDto.serializer(), ServerTimestampBehavior.ESTIMATE)
                    SourceDoc(doc.id, dto, doc.metadata.hasPendingWrites)
                }.getOrNull()
            }
        }

    override fun observeActivity(householdId: String, taskId: String): Flow<List<SourceDoc<ActivityDto>>> =
        activity(householdId, taskId).snapshots(includeMetadataChanges = true).map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                runCatching {
                    val dto = doc.data(ActivityDto.serializer(), ServerTimestampBehavior.ESTIMATE)
                    SourceDoc(doc.id, dto, doc.metadata.hasPendingWrites)
                }.getOrNull()
            }
        }

    override suspend fun commit(householdId: String, writes: List<TaskWrite>) {
        val batch = firestore.batch()
        for (write in writes) {
            when (write) {
                is TaskWrite.Create -> batch.set(task(householdId, write.taskId), TaskDto.serializer(), write.dto)

                is TaskWrite.AddActivity ->
                    batch.set(activity(householdId, write.taskId).document(write.entryId), ActivityDto.serializer(), write.dto)

                is TaskWrite.Count -> batch.updateFields(firestore.document(FirestorePaths.taskCount(householdId))) {
                    "visible" to FieldValue.increment(write.delta)
                }

                is TaskWrite.Update -> batch.updateFields(task(householdId, write.taskId)) {
                    for ((field, value) in write.fields) {
                        when (value) {
                            ServerTime -> field to FieldValue.serverTimestamp
                            null -> field to (null as String?)
                            is String -> field to value
                            is Timestamp -> field to value
                            is DeadlineDto -> field.to(DeadlineDto.serializer(), value)
                            else -> error("Unsupported value for $field")
                        }
                    }
                }
            }
        }
        batch.commit()
    }

    override suspend fun deleteTasks(householdId: String, taskIds: List<String>) {
        for (taskId in taskIds) {
            val batch = firestore.batch()
            activity(householdId, taskId).get().documents.forEach { batch.delete(it.reference) }
            batch.delete(task(householdId, taskId))
            batch.commit()
        }
    }
}
