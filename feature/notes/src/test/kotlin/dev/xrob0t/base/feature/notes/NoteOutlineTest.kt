package dev.xrob0t.base.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shape a note is read by.
 *
 * Pure, and tested as such: which sections nest inside which, and what is on
 * screen when some of them are closed, is arithmetic — and it is the arithmetic
 * that decides where a tap lands and what a scroll position means.
 */
class NoteOutlineTest {
    private fun outline(markdown: String) = parseMarkdown(markdown).children().noteOutline()

    @Test
    fun `a heading takes the blocks written under it`() {
        val sections = outline("# Rear delts\n\ncue one\n\ncue two")

        assertEquals(1, sections.size)
        assertEquals("Rear delts", sections.single().title)
        assertEquals(2, sections.single().blocks.size)
    }

    @Test
    fun `blocks before the first heading belong to no section`() {
        val sections = outline("a preamble\n\n# Rear delts\n\ncue")

        assertEquals(0, sections.first().level)
        assertNull(sections.first().heading)
        assertTrue(sections.first().isCollapsible.not())
        assertEquals("Rear delts", sections[1].title)
    }

    @Test
    fun `a deeper heading nests, a sibling does not`() {
        val sections = outline("# One\n\n## Under one\n\n### Deeper\n\n# Two")

        assertEquals(listOf("One", "Under one", "Deeper", "Two"), sections.map(NoteSection::title))
        assertEquals(listOf(null, 0, 1, null), sections.map(NoteSection::parentId))
    }

    @Test
    fun `closing a section takes its sub-headings with it`() {
        val sections = outline("# One\n\n## Under one\n\n# Two")

        val closed = sections.visibleWith(emptySet()).map(NoteSection::title)
        val open = sections.visibleWith(setOf(0)).map(NoteSection::title)

        assertEquals(listOf("One", "Two"), closed)
        assertEquals(listOf("One", "Under one", "Two"), open)
    }

    @Test
    fun `rows are the headings, plus the blocks of whatever is open`() {
        val sections = outline("# One\n\ncue\n\n# Two\n\ncue")

        assertEquals(2, sections.rows(emptySet()).size)
        assertEquals(3, sections.rows(setOf(0)).size)
        assertEquals(4, sections.rows(setOf(0, 1)).size)
    }

    @Test
    fun `a row key survives its section opening and closing`() {
        val sections = outline("# One\n\ncue\n\n# Two")

        val closed = sections.rows(emptySet()).map(NoteRow::key)
        val open = sections.rows(setOf(0)).map(NoteRow::key)

        assertEquals(listOf("h0", "h1"), closed)
        assertEquals(listOf("h0", "b0.0", "h1"), open)
    }

    @Test
    fun `a heading inside something closed has no row`() {
        val sections = outline("# One\n\n## Under one\n\ntext")

        assertEquals(-1, sections.rows(emptySet()).rowOf(sectionId = 1))
        assertEquals(1, sections.rows(setOf(0)).rowOf(sectionId = 1))
    }

    @Test
    fun `the chain to a section is everything that has to be open for it`() {
        val sections = outline("# One\n\n## Under one\n\n### Deeper")

        assertEquals(setOf(0, 1, 2), sections.chainTo(id = 2))
        assertEquals(setOf(0), sections.chainTo(id = 0))
    }

    @Test
    fun `only headings can be collapsed`() {
        val sections = outline("preamble\n\n# One\n\n## Under one")

        assertEquals(setOf(1, 2), sections.collapsibleIds())
    }

    @Test
    fun `the side index names the top level, wherever the note starts`() {
        val sections = outline("preamble\n\n## One\n\n### Under one\n\n## Two")

        val marks = sections.rows(sections.collapsibleIds())

        assertEquals(listOf("One", "Two"), marks.sectionMarks().map(SectionMark::title))
    }

    @Test
    fun `the index thins out rather than overflowing`() {
        val many = (1..40).joinToString("\n\n") { "# Part $it" }
        val sections = outline(many)

        val marks = sections.rows(emptySet()).sectionMarks(limit = 12)

        assertTrue("12 or fewer names, got ${'$'}{marks.size}", marks.size <= 12)
        assertEquals("Part 1", marks.first().title)
    }

    @Test
    fun `a row belongs to the last chapter at or above it`() {
        val sections = outline("# One\n\ncue\n\n# Two\n\ncue")
        val rows = sections.rows(setOf(0, 1))
        val marks = rows.sectionMarks()

        assertEquals("One", marks.markAt(row = 1)?.title)
        assertEquals("Two", marks.markAt(row = 3)?.title)
        assertEquals("One", marks.markAt(row = 0)?.title)
    }

    @Test
    fun `a row is found again after the rows around it change`() {
        val sections = outline("# One\n\ncue\n\n# Two\n\ncue")

        val opened = sections.rows(setOf(0, 1))

        assertEquals(3, opened.indexOfKey("b1.0", sections))
        assertEquals(2, opened.indexOfKey("h1", sections))
    }

    /** Closing a section takes the paragraph with it; the heading is where it went. */
    @Test
    fun `a row inside something now closed falls back to its heading`() {
        val sections = outline("# One\n\ncue\n\n# Two\n\ncue")

        val closed = sections.rows(emptySet())

        assertEquals(1, closed.indexOfKey("b1.0", sections))
        assertEquals(0, closed.indexOfKey("b0.0", sections))
    }

    /** Close everything from three levels down and you should still see the chapter. */
    @Test
    fun `a row whose heading is folded away too climbs to what encloses it`() {
        val sections = outline("# One\n\n## Under one\n\n### Deeper\n\ncue\n\n# Two")

        val closed = sections.rows(emptySet())

        assertEquals(0, closed.indexOfKey("b2.0", sections))
        assertEquals(0, closed.indexOfKey("h2", sections))
        assertEquals(1, closed.indexOfKey("h3", sections))
    }

    @Test
    fun `a key from another note is not found at all`() {
        val sections = outline("# One\n\ncue")

        assertEquals(-1, sections.rows(emptySet()).indexOfKey("h9", sections))
    }

    @Test
    fun `a note with no headings is one uncollapsible section`() {
        val sections = outline("just some text\n\nand more of it")

        assertEquals(1, sections.size)
        assertTrue(sections.single().isCollapsible.not())
        assertEquals(2, sections.rows(emptySet()).size)
    }
}
