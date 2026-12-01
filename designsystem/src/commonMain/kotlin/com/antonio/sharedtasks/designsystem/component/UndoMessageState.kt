package com.antonio.sharedtasks.designsystem.component

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A message that tells what just happened and offers to undo it. */
class UndoMessage(val text: String, val onUndo: () -> Unit)

/**
 * Holds the message being shown. There is only room for one: showing a new message replaces the
 * previous one, whose action is then considered confirmed and can no longer be undone.
 */
@Stable
class UndoMessageState {

    var current: UndoMessage? by mutableStateOf(null)
        private set

    fun show(message: UndoMessage) {
        current = message
    }

    /** Runs the action of [message] and hides it, unless it has already been replaced or hidden. */
    fun undo(message: UndoMessage) {
        if (current === message) {
            current = null
            message.onUndo()
        }
    }

    /** Hides [message] without running its action, unless it has already been replaced or hidden. */
    fun dismiss(message: UndoMessage) {
        if (current === message) current = null
    }
}
