package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.data.source.ServerTime
import com.antonio.sharedtasks.data.source.TaskFields
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task

/**
 * The fields that differ between [previous] and [new], ready to be written one by one, plus the update time.
 * Empty when nothing changed. Times of "done" and "deleted" are asked of the server when they are set.
 */
internal fun changedFields(previous: Task, new: Task): Map<String, Any?> {
    val fields = linkedMapOf<String, Any?>()
    if (new.title != previous.title) fields[TaskFields.TITLE] = new.title
    if (new.deadline != previous.deadline) fields[TaskFields.DEADLINE] = new.toDto().deadline
    if (new.responsible != previous.responsible) {
        fields[TaskFields.RESPONSIBLE] = when (val r = new.responsible) {
            is Responsible.Person -> r.id.value
            Responsible.Both -> "BOTH"
        }
    }
    if (new.repeat != previous.repeat) fields[TaskFields.REPEAT] = new.repeat.name
    if (new.status != previous.status) fields[TaskFields.STATUS] = new.status.name
    if (new.done?.by != previous.done?.by) {
        fields[TaskFields.DONE_BY] = new.done?.by?.value
        fields[TaskFields.DONE_AT] = if (new.done != null) ServerTime else null
    }
    if ((new.deletedAt != null) != (previous.deletedAt != null)) {
        fields[TaskFields.DELETED_AT] = if (new.deletedAt != null) ServerTime else null
    }
    if (fields.isNotEmpty()) fields[TaskFields.UPDATED_AT] = ServerTime
    return fields
}

