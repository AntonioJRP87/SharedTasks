package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlin.time.Instant

/**
 * A gesture that can be undone: the task [before] and [after] it, when it happened ([at]) and, if marking as done
 * created the next task of a repeating series, that task ([createdNext]).
 */
data class UndoableChange(
    val before: Task,
    val after: Task,
    val at: Instant,
    val createdNext: Task? = null,
)

/** The task after the undo and, if the gesture had created a next task, the id of the one to remove. */
data class UndoResult(
    val task: Task,
    val deleteTaskId: String?,
)

private enum class UndoField {
    TITLE, DEADLINE, RESPONSIBLE, REPEAT, STATUS, DONE, DELETED;

    // Times are assigned by the server, so for "done" and "deleted" only who or whether is compared.
    fun changed(before: Task, after: Task): Boolean = !same(before, after)

    fun same(a: Task, b: Task): Boolean = when (this) {
        TITLE -> a.title == b.title
        DEADLINE -> a.deadline == b.deadline
        RESPONSIBLE -> a.responsible == b.responsible
        REPEAT -> a.repeat == b.repeat
        STATUS -> a.status == b.status
        DONE -> a.done?.by == b.done?.by
        DELETED -> (a.deletedAt != null) == (b.deletedAt != null)
    }

    fun restore(current: Task, before: Task): Task = when (this) {
        TITLE -> current.copy(title = before.title)
        DEADLINE -> current.copy(deadline = before.deadline)
        RESPONSIBLE -> current.copy(responsible = before.responsible)
        REPEAT -> current.copy(repeat = before.repeat)
        STATUS -> current.copy(status = before.status)
        DONE -> current.copy(done = before.done)
        DELETED -> current.copy(deletedAt = before.deletedAt)
    }
}

object UndoAction {

    /**
     * Undoes [change] on the [current] task, but only if it is still within the [UNDO_WINDOW], the task has not
     * been deleted meanwhile and nobody has changed the fields the gesture changed. Fields the gesture did not touch
     * keep whatever the other person did. Otherwise nothing changes and the result is `UndoNotPossible`.
     * [currentNext] is the next task of the series as it is now (null if it does not exist any more).
     */
    operator fun invoke(
        change: UndoableChange,
        current: Task,
        currentNext: Task?,
        now: Instant,
    ): DomainResult<UndoResult> {
        val notPossible = DomainResult.Failure(DomainError.UndoNotPossible)
        if (now > change.at + UNDO_WINDOW) return notPossible

        val fields = UndoField.entries.filter { it.changed(change.before, change.after) }
        if (UndoField.DELETED !in fields && current.deletedAt != null) return notPossible
        if (fields.any { !it.same(current, change.after) }) return notPossible

        val deleteTaskId = when {
            change.createdNext == null || currentNext == null -> null
            isUntouched(currentNext, change.createdNext) -> currentNext.id
            else -> return notPossible
        }

        val restored = fields.fold(current) { task, field -> field.restore(task, change.before) }
        return DomainResult.Success(UndoResult(restored, deleteTaskId))
    }

    // The creation time is set by the server, so it is not compared.
    private fun isUntouched(current: Task, created: Task): Boolean =
        current.title == created.title &&
            current.deadline == created.deadline &&
            current.responsible == created.responsible &&
            current.repeat == created.repeat &&
            current.status == created.status &&
            current.done == null &&
            current.deletedAt == null
}
