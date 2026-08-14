package dev.xrob0t.base.feature.notes.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {
    @Test
    fun `undo walks back and redo walks forward again`() {
        val history = EditHistory("")
        history.push("a")
        history.push("ab")

        assertEquals("a", history.undo())
        assertEquals("", history.undo())
        assertEquals("a", history.redo())
        assertEquals("ab", history.redo())
    }

    @Test
    fun `there is nothing to undo at the start, nor to redo at the end`() {
        val history = EditHistory("start")

        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals("start", history.undo())
        assertEquals("start", history.redo())
    }

    /** Typing after an undo is a new branch: the old future is unreachable. */
    @Test
    fun `editing after an undo discards what was redoable`() {
        val history = EditHistory("")
        history.push("a")
        history.push("ab")
        history.undo()

        history.push("ax")

        // "ab" is gone for good; "a" is still behind us, because it happened.
        assertFalse(history.canRedo)
        assertEquals("a", history.undo())
        assertEquals("", history.undo())
        assertEquals("a", history.redo())
        assertEquals("ax", history.redo())
    }

    /** Otherwise an undo would hand back one letter at a time. */
    @Test
    fun `coalescing merges a run of typing into one step`() {
        val history = EditHistory("")
        history.push("h")
        history.push("he", coalesce = true)
        history.push("hel", coalesce = true)

        assertEquals("", history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun `coalescing cannot eat the state a note was opened with`() {
        val history = EditHistory("saved")
        history.push("saved!", coalesce = true)

        assertEquals("saved", history.undo())
    }

    @Test
    fun `an unchanged value is not a step`() {
        val history = EditHistory("a")
        history.push("a")

        assertFalse(history.canUndo)
    }

    @Test
    fun `the oldest entries fall off the end, and the rest still work`() {
        val history = EditHistory(0, limit = 3)
        (1..5).forEach { history.push(it) }

        assertEquals(4, history.undo())
        assertEquals(3, history.undo())
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
    }
}
