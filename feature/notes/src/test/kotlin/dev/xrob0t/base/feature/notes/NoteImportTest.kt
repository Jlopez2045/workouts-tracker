package dev.xrob0t.base.feature.notes

import dev.xrob0t.base.core.model.Note
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteImportTest {
    @Test
    fun `drops the extension`() {
        assertEquals("Squat cues", noteTitleOf("Squat cues.md"))
        assertEquals("shopping", noteTitleOf("shopping.txt"))
    }

    @Test
    fun `keeps a name that has no extension`() {
        assertEquals("README", noteTitleOf("README"))
    }

    @Test
    fun `keeps dots inside the name`() {
        assertEquals("2026.02.14 session", noteTitleOf("2026.02.14 session.markdown"))
    }

    @Test
    fun `drops a leading path`() {
        assertEquals("notes", noteTitleOf("/storage/emulated/0/Download/notes.md"))
    }

    @Test
    fun `is empty for a name that is only an extension`() {
        assertEquals("", noteTitleOf(".md"))
        assertEquals("", noteTitleOf(""))
    }

    @Test
    fun `caps an overlong name at the title limit`() {
        val name = "a".repeat(Note.TITLE_MAX_LENGTH + 40) + ".md"

        assertEquals(Note.TITLE_MAX_LENGTH, noteTitleOf(name).length)
    }
}
