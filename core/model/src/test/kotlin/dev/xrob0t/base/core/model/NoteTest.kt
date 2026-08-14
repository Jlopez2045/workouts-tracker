package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTest {
    @Test
    fun `a note needs a title or a body, not both`() {
        assertNull(NoteDraft(title = "Rear delt cue").localError())
        assertNull(NoteDraft(body = "elbows lead, thumbs down").localError())
        assertNotNull(NoteDraft().localError())
    }

    /** Tags that do not agree cannot be filtered on, which is the point of having them. */
    @Test
    fun `tags are normalised so one idea is one tag`() {
        assertEquals("rear delt", "  Rear   Delt ".asTag())
        assertEquals("technique", "TECHNIQUE".asTag())
        assertNull("   ".asTag())
    }

    @Test
    fun `saving normalises and de-duplicates the tags`() {
        val draft = NoteDraft(title = "Cue", tags = setOf("Technique", "technique ", "Rear Delt"))

        val note = (draft.validate(createdAtUtcMillis = 1L, nowUtcMillis = 2L) as DataResult.Success).data

        assertEquals(setOf("technique", "rear delt"), note.tags)
    }

    @Test
    fun `links are read out of the body, in order, without duplicates`() {
        val note = note(
            body = """
                Watch https://youtube.com/a first.
                Then https://example.com/b (worth it), and https://youtube.com/a again.
            """.trimIndent(),
        )

        assertEquals(listOf("https://youtube.com/a", "https://example.com/b"), note.links)
    }

    /** "see https://a.com/b." ends a sentence, not a path. */
    @Test
    fun `trailing punctuation is not part of the link`() {
        assertEquals(listOf("https://a.com/b"), note(body = "see https://a.com/b.").links)
    }

    @Test
    fun `a scheme that is not http is not a link`() {
        assertTrue(note(body = "javascript:alert(1) and file:///etc/passwd").links.isEmpty())
    }

    /** The list shows the first line of prose, not the first line of markup. */
    @Test
    fun `the summary skips headings and markers`() {
        assertEquals("Rear delts", note(body = "# Rear delts\n\n- elbows lead\n").summary)
    }

    @Test
    fun `the summary strips the marks rather than showing them`() {
        assertEquals("elbows lead, thumbs down", note(body = "- **elbows lead**, thumbs down").summary)
    }

    @Test
    fun `an over-long title is refused, and too many tags are too`() {
        assertNotNull(NoteDraft(title = "x".repeat(200)).localError())
        assertNotNull(NoteDraft(title = "Cue", tags = (1..20).map(Int::toString).toSet()).localError())
    }

    @Test
    fun `editing keeps when the note was written and moves when it was touched`() {
        val draft = NoteDraft(id = NoteId(1), title = "Cue")

        val note = (draft.validate(createdAtUtcMillis = 100L, nowUtcMillis = 500L) as DataResult.Success).data

        assertEquals(100L, note.createdAtUtcMillis)
        assertEquals(500L, note.updatedAtUtcMillis)
    }

    private fun note(body: String) = Note.fromStorage(
        id = NoteId(1),
        title = "",
        body = body,
        tags = emptySet(),
        exerciseIds = emptyList(),
        isPinned = false,
        createdAtUtcMillis = 0L,
        updatedAtUtcMillis = 0L,
    )
}
