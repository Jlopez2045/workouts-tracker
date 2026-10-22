package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseStandardTest {
    @Test
    fun `the line joins setup and tempo, omitting what is absent`() {
        assertEquals("S:4 H:2 T:3-1-1-0", parse("S:4 H:2", "3-1-1-0").notation())
        assertEquals("S:4 H:2", parse("S:4 H:2", "").notation())
        assertEquals("T:3-1-1-0", parse("", "3110").notation())
        assertEquals("", ExerciseStandard.NONE.notation())
    }

    @Test
    fun `a blank tempo is no tempo, not an error`() {
        assertTrue(ExerciseStandard.isTempoReadable(""))
        assertNull(parse("S:4", "  ").tempo)
        assertFalse(ExerciseStandard.isTempoReadable("slow"))
    }

    @Test
    fun `either unreadable line makes the standard unreadable`() {
        assertNull(ExerciseStandard.parse("seat four", "3-1-1-0"))
        assertNull(ExerciseStandard.parse("S:4", "slow"))
    }

    /** The comparison the revision log and the editor rely on. */
    @Test
    fun `standards compare by value, however they were typed`() {
        assertEquals(parse("H:2 S:4", "3110"), parse("S:4 H:2", "3-1-1-0"))
        assertNotEquals(parse("S:4", "3-1-1-0"), parse("S:4", "2-1-1-0"))
        assertTrue(parse("", "").isEmpty)
    }

    @Test
    fun `unreadable stored lines degrade part by part`() {
        val standard = ExerciseStandard.fromStorage(setup = "garbage", tempo = "4-0-1-2")

        assertTrue(standard.setup.isEmpty)
        assertEquals("4-0-1-2", standard.tempo?.notation())
        assertNull(ExerciseStandard.fromStorage(setup = "S:4", tempo = "").tempo)
    }

    private fun parse(setup: String, tempo: String): ExerciseStandard =
        requireNotNull(ExerciseStandard.parse(setup, tempo)) { "expected \"$setup\" / \"$tempo\" to parse" }
}
