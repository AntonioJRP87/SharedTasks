package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.error.toDomainError
import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.SourceDoc
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.data.source.TaskWrite
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.Synced
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.repository.TaskRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.CompletionResult
import com.antonio.sharedtasks.domain.task.TaskHistory
import com.antonio.sharedtasks.domain.task.TaskList
import com.antonio.sharedtasks.domain.task.TaskUpdate
import com.antonio.sharedtasks.domain.task.UndoResult
import com.antonio.sharedtasks.domain.task.canBePurged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/**
 * Tasks of the household of the current person. Every change is written field by field, in one batch together
 * with its activity lines, so two people changing different fields keep both changes (FR-36).
 */
class TaskRepositoryImpl(
    private val source: TaskSource,
    private val households: HouseholdIdProvider,
) : TaskRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> inHousehold(block: (String) -> Flow<T>, whenNone: T): Flow<T> =
        households.observeHouseholdId().flatMapLatest { id -> if (id == null) flowOf(whenNone) else block(id) }

    private fun allTasks(): Flow<List<Synced<Task>>> = inHousehold(
        block = { id -> source.observeTasks(id).map { docs -> docs.mapNotNull { it.toSynced() } } },
        whenNone = emptyList(),
    )

    override fun observeTasks(): Flow<List<Synced<Task>>> = allTasks().map { tasks ->
        val visible = TaskList.visible(tasks.map { it.value }).map { it.id }.toSet()
        tasks.filter { it.value.id in visible }
    }

    override fun observeHistory(): Flow<List<Synced<Task>>> = allTasks().map { tasks ->
        val byId = tasks.associateBy { it.value.id }
        TaskHistory.of(tasks.map { it.value }).mapNotNull { byId[it.id] }
    }

    override fun observeTask(taskId: String): Flow<Synced<Task>?> = inHousehold(
        block = { id -> source.observeTask(id, taskId).map { it?.toSynced() } },
        whenNone = null,
    )

    override suspend fun create(task: Task, activity: ActivityEntry): DomainResult<Unit> = write(
        TaskWrite.Create(task.id, task.toDto()),
        TaskWrite.AddActivity(task.id, activity.id, activity.toDto()),
    )

    override suspend fun update(previous: Task, update: TaskUpdate): DomainResult<Unit> =
        write(*changes(previous, update.task, update.activity).toTypedArray())

    override suspend fun complete(previous: Task, result: CompletionResult): DomainResult<Unit> {
        val writes = changes(previous, result.completed, listOf(result.activity)) +
            listOfNotNull(result.next?.let { TaskWrite.Create(it.id, it.toDto()) })
        return write(*writes.toTypedArray())
    }

    override suspend fun delete(previous: Task, deleted: Task): DomainResult<Unit> =
        write(*changes(previous, deleted, emptyList()).toTypedArray())

    override suspend fun undo(current: Task, result: UndoResult): DomainResult<Unit> {
        val writes = changes(current, result.task, emptyList()).toMutableList()
        result.deleteTaskId?.let { nextId ->
            // The next task is deleted like any other (hidden now, removed for good after the undo window).
            val next = observeTask(nextId).first()?.value ?: return@let
            writes += changes(next, next.copy(deletedAt = Instant.fromEpochSeconds(0)), emptyList())
        }
        return write(*writes.toTypedArray())
    }

    override suspend fun purgeExpired(now: Instant): DomainResult<Unit> = guard {
        val householdId = households.observeHouseholdId().first() ?: return@guard notFound()
        val expired = source.observeTasks(householdId).first()
            .mapNotNull { it.toSynced()?.value }
            .filter { it.canBePurged(now) }
            .map { it.id }
        if (expired.isNotEmpty()) source.deleteTasks(householdId, expired)
        DomainResult.Success(Unit)
    }

    private fun changes(previous: Task, new: Task, activity: List<ActivityEntry>): List<TaskWrite> {
        val fields = changedFields(previous, new)
        return buildList {
            if (fields.isNotEmpty()) add(TaskWrite.Update(previous.id, fields))
            activity.forEach { add(TaskWrite.AddActivity(previous.id, it.id, it.toDto())) }
        }
    }

    private suspend fun write(vararg writes: TaskWrite): DomainResult<Unit> = guard {
        if (writes.isEmpty()) return@guard DomainResult.Success(Unit)
        val householdId = households.observeHouseholdId().first() ?: return@guard notFound()
        source.commit(householdId, writes.toList() + listOfNotNull(countOf(writes.toList())))
        DomainResult.Success(Unit)
    }

    // What the batch does to the number of tasks that are not deleted, or null if it leaves it as it is.
    private fun countOf(writes: List<TaskWrite>): TaskWrite.Count? {
        val delta = writes.sumOf { write ->
            when {
                write is TaskWrite.Create -> 1
                write is TaskWrite.Update && TaskFields.DELETED_AT in write.fields ->
                    if (write.fields[TaskFields.DELETED_AT] == null) 1 else -1
                else -> 0
            }
        }
        return if (delta == 0) null else TaskWrite.Count(delta)
    }

    private fun notFound(): DomainResult<Unit> = DomainResult.Failure(DomainError.NotFound)

    private suspend fun guard(block: suspend () -> DomainResult<Unit>): DomainResult<Unit> =
        try {
            block()
        } catch (e: Throwable) {
            DomainResult.Failure(e.toDomainError())
        }
}

internal fun SourceDoc<com.antonio.sharedtasks.data.dto.TaskDto>.toSynced(): Synced<Task>? =
    (data.toDomain(id) as? DomainResult.Success)?.value?.let { Synced(it, hasPendingWrites) }

