package dev.xrob0t.base.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The block classifier, which is the part with a rule per line.
 *
 * Written against [blockKindOf] rather than the composable so it runs on the
 * JVM: the styling needs a theme, the classification needs nothing.
 */
class MarkdownBlocksTest {
    @Test
    fun `a dash starts a bullet`() {
        assertEquals(MarkdownLine.Kind.BULLET, blockKindOf("- elbows lead"))
        assertEquals(MarkdownLine.Kind.BULLET, blockKindOf("* elbows lead"))
        assertEquals(MarkdownLine.Kind.BULLET, blockKindOf("  - nested"))
    }

    @Test
    fun `a number starts a numbered item`() {
        assertEquals(MarkdownLine.Kind.NUMBERED, blockKindOf("1. warm up"))
        assertEquals(MarkdownLine.Kind.NUMBERED, blockKindOf("2) then work"))
    }

    @Test
    fun `hashes are headings and an angle bracket is a quote`() {
        assertEquals(MarkdownLine.Kind.HEADING, blockKindOf("# Rear delts"))
        assertEquals(MarkdownLine.Kind.SUBHEADING, blockKindOf("## Cues"))
        assertEquals(MarkdownLine.Kind.QUOTE, blockKindOf("> worth rewatching"))
    }

    /** Anything unrecognised has to survive as the prose it already is. */
    @Test
    fun `ordinary text stays a paragraph`() {
        assertEquals(MarkdownLine.Kind.PARAGRAPH, blockKindOf("elbows lead, thumbs down"))
        assertEquals(MarkdownLine.Kind.PARAGRAPH, blockKindOf("3kg is not a list"))
        assertEquals(MarkdownLine.Kind.PARAGRAPH, blockKindOf("#nohash"))
        assertEquals(MarkdownLine.Kind.BLANK, blockKindOf("   "))
    }

    @Test
    fun `indentation is counted in levels, and bounded`() {
        assertEquals(0, indentOf("- one"))
        assertEquals(1, indentOf("  - two"))
        assertEquals(3, indentOf("                - far"))
    }
}
