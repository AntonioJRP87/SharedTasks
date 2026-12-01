package com.antonio.sharedtasks.designsystem.component

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class UndoMessageStateTest {

    private class Counter {
        var undone = 0
    }

    private fun message(text: String, counter: Counter = Counter()) = UndoMessage(text) { counter.undone++ }

    @Test
    fun startsWithoutAMessage() {
        assertNull(UndoMessageState().current)
    }

    @Test
    fun showingAMessageMakesItTheCurrentOne() {
        val state = UndoMessageState()
        val first = message("Pospuesta")

        state.show(first)

        assertSame(first, state.current)
    }

    @Test
    fun aSecondMessageReplacesTheFirst() {
        val state = UndoMessageState()
        val second = message("Reasignada")

        state.show(message("Pospuesta"))
        state.show(second)

        assertSame(second, state.current)
    }

    @Test
    fun undoingTheCurrentMessageRunsItsActionOnceAndHidesIt() {
        val state = UndoMessageState()
        val counter = Counter()
        val current = message("Pospuesta", counter)
        state.show(current)

        state.undo(current)
        state.undo(current)

        assertEquals(1, counter.undone)
        assertNull(state.current)
    }

    @Test
    fun theUndoOfAReplacedMessageIsNoLongerOffered() {
        val state = UndoMessageState()
        val firstCounter = Counter()
        val secondCounter = Counter()
        val first = message("Pospuesta", firstCounter)
        val second = message("Reasignada", secondCounter)
        state.show(first)
        state.show(second)

        state.undo(first)

        assertEquals(0, firstCounter.undone)
        assertEquals(0, secondCounter.undone)
        assertSame(second, state.current)
    }

    @Test
    fun dismissingAMessageDoesNotRunItsAction() {
        val state = UndoMessageState()
        val counter = Counter()
        val current = message("Pospuesta", counter)
        state.show(current)

        state.dismiss(current)

        assertEquals(0, counter.undone)
        assertNull(state.current)
    }

    @Test
    fun dismissingAReplacedMessageKeepsTheCurrentOne() {
        val state = UndoMessageState()
        val first = message("Pospuesta")
        val second = message("Reasignada")
        state.show(first)
        state.show(second)

        state.dismiss(first)

        assertSame(second, state.current)
    }
}
