package dev.xrob0t.base.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The stored reading position, which is parsed from a file anyone holding the
 * device can edit — so the only thing that matters here is that nothing but a
 * position this app wrote ever comes back out.
 */
class NoteReadingPositionTest {
    @Test
    fun `a position survives the round trip`() {
        val position = NoteReadingPosition(row = 12, offset = 340, expanded = setOf(3, 4, 7), fingerprint = 8123)

        assertEquals(position, position.encode().decode())
    }

    @Test
    fun `a note read at the top with nothing open is still a position`() {
        val position = NoteReadingPosition(row = 0, offset = 0, expanded = emptySet(), fingerprint = 0)

        assertEquals(position, position.encode().decode())
    }

    @Test
    fun `nothing this app wrote is nothing at all`() {
        assertNull("".decode())
        assertNull("garbage".decode())
        assertNull("1:2".decode())
        assertNull("1:2:3:4:5".decode())
        assertNull("x:2:3:".decode())
        assertNull("1:y:3:".decode())
        assertNull("1:2:z:".decode())
    }

    @Test
    fun `a negative row or offset is not a place in a list`() {
        assertNull("-1:0:5:".decode())
        assertNull("0:-4:5:".decode())
    }

    @Test
    fun `section ids that are not numbers are dropped, not fatal`() {
        val restored = "1:2:9:3,,x,4".decode()

        assertEquals(setOf(3, 4), restored?.expanded)
    }
}
