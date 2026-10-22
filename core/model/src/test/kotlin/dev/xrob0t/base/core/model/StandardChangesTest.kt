package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StandardChangesTest {
    private fun revision(at: Long, setup: String = "", tempo: String = "") =
        StandardRevision(requireNotNull(ExerciseStandard.parse(setup, tempo)), reason = "", recordedAtUtcMillis = at)

    @Test
    fun `the first card documents the lift and changes nothing`() {
        assertEquals(emptyList<Long>(), listOf(revision(1, setup = "S:4")).changeTimes())
    }

    /** A card written in two sittings — setup one day, tempo the next — is one card. */
    @Test
    fun `filling in what was left blank is not a change`() {
        val revisions = listOf(revision(1, setup = "S:4"), revision(2, setup = "S:4 H:2", tempo = "2-0-1-0"))

        assertEquals(emptyList<Long>(), revisions.changeTimes())
    }

    @Test
    fun `a setting read differently, removed, or a new tempo is a change`() {
        val revisions = listOf(
            revision(1, setup = "S:4 H:2", tempo = "2-0-1-0"),
            revision(2, setup = "S:5 H:2", tempo = "2-0-1-0"),
            revision(3, setup = "S:5", tempo = "2-0-1-0"),
            revision(4, setup = "S:5", tempo = "3-1-1-0"),
        )

        assertEquals(listOf(2L, 3L, 4L), revisions.changeTimes())
    }
}
