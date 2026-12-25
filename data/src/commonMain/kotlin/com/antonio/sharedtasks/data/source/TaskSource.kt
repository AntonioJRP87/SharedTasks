package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.TaskDto
import kotlinx.coroutines.flow.Flow

/** A document read from the source, with whether its last change has not reached the server yet (FR-35). */
data class SourceDoc<out T>(
    val id: String,
    val data: T,
    val hasPendingWrites: Boolean,
)

/** Names of the task fields that can be updated one by one. */
object TaskFields {
    const val TITLE = "title"
    const val DEADLINE = "deadline"
    const val RESPONSIBLE = "responsible"
    const val REPEAT = "repeat"
    const val STATUS = "status"
    const val DONE_BY = "doneBy"
    const val DONE_AT = "doneAt"
    const val DELETED_AT = "deletedAt"
    const val UPDATED_AT = "updatedAt"
}

/** Stands for "the time of the server" as the value of a time field. */
data object ServerTime

sealed interface TaskWrite {
    /** Sets a whole document. Used only for new tasks (also the idempotent next period of a repeating task). */
    data class Create(val taskId: String, val dto: TaskDto) : TaskWrite

    /**
     * Changes only the given fields. A value is a String, null, a Timestamp, a DeadlineDto or [ServerTime].
     * Never the whole document: that is what keeps changes to different fields from overwriting each other.
     */
    data class Update(val taskId: String, val fields: Map<String, Any?>) : TaskWrite

    data class AddActivity(val taskId: String, val entryId: String, val dto: ActivityDto) : TaskWrite

    /**
     * Moves the number of tasks that are not deleted, in the same batch as the write that creates, deletes or brings
     * one back: the security rules refuse one without the other, and the move over 500 tasks (006: FR-12).
     */
    data class Count(val delta: Int) : TaskWrite
}

/** The tasks of a household and their activity. The real one talks to Firestore; tests use a fake. */
interface TaskSource {
    fun observeTasks(householdId: String): Flow<List<SourceDoc<TaskDto>>>
    fun observeTask(householdId: String, taskId: String): Flow<SourceDoc<TaskDto>?>
    fun observeActivity(householdId: String, taskId: String): Flow<List<SourceDoc<ActivityDto>>>

    /** Applies all the writes or none. Throws the Firestore exception if they are refused. */
    suspend fun commit(householdId: String, writes: List<TaskWrite>)

    /** Removes the tasks for good, together with their activity. */
    suspend fun deleteTasks(householdId: String, taskIds: List<String>)
}

/** The id of the household of the current person, as it changes (it does when linking or unlinking). */
interface HouseholdIdProvider {
    fun observeHouseholdId(): Flow<String?>
}
