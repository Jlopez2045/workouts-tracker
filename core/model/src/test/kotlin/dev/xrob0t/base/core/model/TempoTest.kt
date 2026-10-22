package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The tempo grammar: each case is a way two tempos could compare wrongly. */
class TempoTest {
    @Test
    fun `the four phases are read lowering first`() {
        val tempo = parse("3-1-2-0")

        assertEquals(TempoPhase.Seconds(3), tempo.lowering)
        assertEquals(TempoPhase.Seconds(1), tempo.pauseAfterLowering)
        assertEquals(TempoPhase.Seconds(2), tempo.lift)
        assertEquals(TempoPhase.Seconds(0), tempo.pauseAfterLifting)
    }

    /** `3110` is how most programmes print it; stored hyphenated so it is never read as a number. */
    @Test
    fun `compact and hyphenated forms are the same tempo`() {
        assertEquals(parse("3-1-1-0"), parse("3110"))
        assertEquals("3-1-1-0", parse("3110").notation())
    }

    @Test
    fun `an explosive lift is written X, in either case`() {
        assertEquals(TempoPhase.Explosive, parse("2-1-X-0").lift)
        assertEquals("2-1-X-0", parse("21x0").notation())
    }

    /** An explosive lowering is a dropped weight; an explosive pause is not a pause. */
    @Test
    fun `only the lift may be explosive`() {
        assertNull(Tempo.parse("X-1-1-0"))
        assertNull(Tempo.parse("3-X-1-0"))
        assertNull(Tempo.parse("3-1-1-X"))
    }

    @Test
    fun `malformed lines are refused rather than guessed at`() {
        assertNull(Tempo.parse("3-11-0"))
        assertNull(Tempo.parse("311"))
        assertNull(Tempo.parse("31100"))
        assertNull(Tempo.parse("10-0-1-0"))
        assertNull(Tempo.parse("3 1 1 0"))
        assertNull(Tempo.parse("slow"))
        assertNull(Tempo.parse(""))
    }

    @Test
    fun `surrounding whitespace is not part of the tempo`() {
        assertEquals(parse("3-1-1-0"), parse("  3-1-1-0 "))
    }

    /** The comparison the revision log relies on to notice a tempo change. */
    @Test
    fun `a different phase is a different tempo`() {
        assertNotEquals(parse("3-1-1-0"), parse("2-1-1-0"))
        assertNotEquals(parse("2-1-1-0"), parse("2-1-X-0"))
    }

    @Test
    fun `a phase outside a single digit cannot be constructed`() {
        assertThrows(IllegalArgumentException::class.java) { TempoPhase.Seconds(TempoPhase.Seconds.MAX + 1) }
    }

    private fun parse(text: String): Tempo = requireNotNull(Tempo.parse(text)) { "expected \"$text\" to parse" }
}
