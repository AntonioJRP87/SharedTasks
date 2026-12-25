package com.antonio.sharedtasks.data.fake

import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.DeadlineDto
import com.antonio.sharedtasks.data.dto.TaskDto
import com.antonio.sharedtasks.data.source.ServerTime
import com.antonio.sharedtasks.data.source.SourceDoc
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.data.source.TaskWrite
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * A hand-written stand-in for Firestore with the behavior the repositories rely on: writes by field (so changes to
 * different fields combine and, on the same field, the last write to arrive wins), server times resolved when a
 * write arrives, batches that apply entirely or not at all, and the same refusals as the planned security rules.
 * Clients share one fake, so the order of calls is the order in which writes reach the "server".
 */
class FakeTaskSource(var serverSeconds: Long = 1_800_000_000) : TaskSource {

    private val tasks = mutableMapOf<String, MutableMap<String, TaskDto>>()
    private val activity = mutableMapOf<String, MutableMap<String, ActivityDto>>()
    private val changes = MutableStateFlow(0)

    /** Every batch received, in order, for tests that check exactly what was written. */
    val commits = mutableListOf<List<TaskWrite>>()
    /** The counter of visible tasks of each household, kept as the server keeps it. */
    val counts = mutableMapOf<String, Int>()
    fun count(householdId: String) = counts[householdId] ?: 0

    val pendingTaskIds = mutableSetOf<String>()
    var failWith: Throwable? = null

    /** Households whose listener is refused, as the old one is after the pointer moves. */
    val refused = mutableSetOf<String>()

    /** Makes every listener send what it has again, as a change of metadata does. */
    fun refresh() {
        changes.value++
    }

    fun taskDocs(householdId: String): Map<String, TaskDto> = tasks[householdId].orEmpty().toMap()
    fun activityDocs(householdId: String, taskId: String): Map<String, ActivityDto> =
        activity["$householdId/$taskId"].orEmpty().toMap()

    /** Puts a document in as if it was already there. */
    fun seed(householdId: String, taskId: String, dto: TaskDto) {
        tasks.getOrPut(householdId) { mutableMapOf() }[taskId] = dto
        if (dto.deletedAt == null) counts[householdId] = count(householdId) + 1
        changes.value++
    }

    override fun observeTasks(householdId: String): Flow<List<SourceDoc<TaskDto>>> =
        changes.map {
            check(householdId !in refused) { "permission denied" }
            taskDocs(householdId).map { (id, dto) -> SourceDoc(id, dto, id in pendingTaskIds) }
        }

    override fun observeTask(householdId: String, taskId: String): Flow<SourceDoc<TaskDto>?> =
        changes.map { taskDocs(householdId)[taskId]?.let { SourceDoc(taskId, it, taskId in pendingTaskIds) } }

    override fun observeActivity(householdId: String, taskId: String): Flow<List<SourceDoc<ActivityDto>>> =
        changes.map { activityDocs(householdId, taskId).map { (id, dto) -> SourceDoc(id, dto, false) } }

    override suspend fun commit(householdId: String, writes: List<TaskWrite>) {
        failWith?.let { throw it }
        commits += writes
        val newTasks = taskDocs(householdId).toMutableMap()
        val newActivity = activity.mapValues { it.value.toMutableMap() }.toMutableMap()
        var newCount = count(householdId)
        for (write in writes) {
            when (write) {
                is TaskWrite.Count -> {
                    newCount += write.delta
                    if (newCount !in 0..500) denied()
                }
                is TaskWrite.Create -> {
                    val existing = newTasks[write.taskId]
                    val created = write.dto.resolved()
                    // The rules let the same document be set again only if nothing but server times would change.
                    if (existing != null && existing.withoutTimes() != created.withoutTimes()) denied()
                    if (existing == null) newTasks[write.taskId] = created
                }
                is TaskWrite.Update -> {
                    val existing = newTasks[write.taskId] ?: throw FirebaseFirestoreException("missing", FirestoreExceptionCode.NOT_FOUND)
                    // A deleted task only accepts being brought back; any other edit loses to the deletion.
                    if (existing.deletedAt != null && !write.isRestore()) denied()
                    newTasks[write.taskId] = write.fields.entries.fold(existing) { dto, (field, value) -> dto.with(field, value) }
                }
                is TaskWrite.AddActivity -> {
                    if (newTasks[write.taskId] == null) throw FirebaseFirestoreException("missing", FirestoreExceptionCode.NOT_FOUND)
                    val lines = newActivity.getOrPut("$householdId/${write.taskId}") { mutableMapOf() }
                    if (write.entryId in lines) denied()
                    lines[write.entryId] = write.dto.copy(at = Timestamp(serverSeconds, 0))
                }
            }
        }
        tasks[householdId] = newTasks
        counts[householdId] = newCount
        activity.clear()
        activity.putAll(newActivity)
        changes.value++
    }

    override suspend fun deleteTasks(householdId: String, taskIds: List<String>) {
        failWith?.let { throw it }
        for (id in taskIds) {
            tasks[householdId]?.remove(id)
            activity.remove("$householdId/$id")
        }
        changes.value++
    }

    private fun denied(): Nothing = throw FirebaseFirestoreException("denied", FirestoreExceptionCode.PERMISSION_DENIED)

    private fun TaskWrite.Update.isRestore(): Boolean =
        fields.keys.all { it == TaskFields.DELETED_AT || it == TaskFields.UPDATED_AT } && fields[TaskFields.DELETED_AT] == null

    private fun TaskDto.withoutTimes() = copy(createdAt = null, updatedAt = null, doneAt = null, deletedAt = null)

    private fun BaseTimestamp?.resolved(): BaseTimestamp? = if (this == Timestamp.ServerTimestamp) Timestamp(serverSeconds, 0) else this

    private fun TaskDto.resolved() = copy(createdAt = createdAt.resolved(), updatedAt = updatedAt.resolved(), doneAt = doneAt.resolved(), deletedAt = deletedAt.resolved())

    private fun Any?.asTime(): BaseTimestamp? = when (this) {
        null -> null
        ServerTime -> Timestamp(serverSeconds, 0)
        is Timestamp -> this
        else -> error("Not a time: $this")
    }

    private fun TaskDto.with(field: String, value: Any?): TaskDto = when (field) {
        TaskFields.TITLE -> copy(title = value as String)
        TaskFields.DEADLINE -> copy(deadline = value as DeadlineDto)
        TaskFields.RESPONSIBLE -> copy(responsible = value as String)
        TaskFields.REPEAT -> copy(repeat = value as String)
        TaskFields.STATUS -> copy(status = value as String)
        TaskFields.DONE_BY -> copy(doneBy = value as String?)
        TaskFields.DONE_AT -> copy(doneAt = value.asTime())
        TaskFields.DELETED_AT -> copy(deletedAt = value.asTime())
        TaskFields.UPDATED_AT -> copy(updatedAt = value.asTime())
        else -> error("Unknown task field: $field")
    }
}
