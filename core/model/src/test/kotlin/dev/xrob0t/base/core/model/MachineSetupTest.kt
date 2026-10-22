package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The setup grammar: each case is a way two setups could compare wrongly. */
class MachineSetupTest {
    @Test
    fun `a line parses into slots and prints back canonically`() {
        val setup = parse("S:3 H:2 R:2-7")

        assertEquals("3", setup[SetupSlot.SEAT]?.text)
        assertEquals("2", setup[SetupSlot.HANDLE]?.text)
        assertEquals("2-7", setup[SetupSlot.RANGE]?.text)
        assertEquals("S:3 H:2 R:2-7", setup.notation())
    }

    /** Slot order is the type's, not the typist's — or nothing would be comparable. */
    @Test
    fun `slots print in a fixed order however they were typed`() {
        assertEquals("S:3 H:2", parse("H:2 S:3").notation())
        assertEquals(parse("S:3 H:2"), parse("H:2 S:3"))
    }

    @Test
    fun `keys and values are case insensitive, and normalise to one form`() {
        assertEquals("S:B", parse("s:b").notation())
        assertEquals(parse("P:A"), parse("p:a"))
    }

    @Test
    fun `extra whitespace is not a different setup`() {
        assertEquals("S:3 P:1", parse("  S:3   P:1  ").notation())
        assertEquals(parse("S:3 P:1"), parse("S:3\tP:1"))
    }

    @Test
    fun `blank is a valid setup with nothing in it`() {
        assertTrue(parse("").isEmpty)
        assertTrue(parse("   ").isEmpty)
        assertEquals("", parse("").notation())
    }

    /** A setup cannot say the seat is both 3 and 4. */
    @Test
    fun `a repeated slot is rejected`() {
        assertNull(MachineSetup.parse("S:3 S:4"))
        assertNull(MachineSetup.parse("S:3 s:3"))
    }

    /**
     * The closed key set is the feature. Accepting `X:1` would make the grammar
     * an open vocabulary, which is a note with punctuation.
     */
    @Test
    fun `an unknown key is rejected`() {
        assertNull(MachineSetup.parse("X:1"))
        assertNull(MachineSetup.parse("SEAT:3"))
    }

    @Test
    fun `a malformed token is rejected`() {
        assertNull(MachineSetup.parse("S3"))
        assertNull(MachineSetup.parse("S:"))
        assertNull(MachineSetup.parse("S:3:4"))
        assertNull(MachineSetup.parse(":3"))
        assertNull(MachineSetup.parse("S:3 nonsense"))
    }

    /** A "value" this long is a sentence, and a sentence belongs in the notes. */
    @Test
    fun `an overlong value is rejected`() {
        assertNull(MachineSetup.parse("H:" + "A".repeat(SetupValue.MAX_LENGTH + 1)))
        assertTrue(MachineSetup.parse("H:" + "A".repeat(SetupValue.MAX_LENGTH)) != null)
    }

    @Test
    fun `the marks real labels use are accepted`() {
        assertEquals("R:2-7", parse("R:2-7").notation())
        assertEquals("P:1/2", parse("P:1/2").notation())
        assertEquals("S:1.5", parse("S:1.5").notation())
    }

    /** Every slot, so the print order is pinned rather than assumed. */
    @Test
    fun `all five slots print bottom of the machine upward`() {
        assertEquals("S:1 P:2 H:3 R:4 F:5", parse("F:5 R:4 H:3 P:2 S:1").notation())
    }

    @Test
    fun `notation round trips through parse unchanged`() {
        val line = "S:3 P:B H:NEUT R:2-7 F:1.5"

        assertEquals(line, parse(line).notation())
    }

    /**
     * The comparison the revision log depends on: if these compared equal, a
     * real change to the machine would go unrecorded.
     */
    @Test
    fun `a different value is a different setup`() {
        assertNotEquals(parse("S:3"), parse("S:4"))
        assertNotEquals(parse("S:3"), parse("P:3"))
        assertNotEquals(parse("S:3"), parse("S:3 H:2"))
    }

    /** A row the app cannot read must not take the screen down with it. */
    @Test
    fun `an unreadable stored line degrades to nothing rather than throwing`() {
        assertTrue(MachineSetup.fromStorage("who knows").isEmpty)
        assertEquals("S:3", MachineSetup.fromStorage("S:3").notation())
    }

    private fun parse(text: String): MachineSetup =
        requireNotNull(MachineSetup.parse(text)) { "expected \"$text\" to parse" }
}
