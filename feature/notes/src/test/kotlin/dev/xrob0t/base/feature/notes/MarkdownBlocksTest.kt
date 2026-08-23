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
        assertEquals(BlockKind.BULLET, blockKindOf("- elbows lead"))
        assertEquals(BlockKind.BULLET, blockKindOf("* elbows lead"))
        assertEquals(BlockKind.BULLET, blockKindOf("  - nested"))
    }

    @Test
    fun `a number starts a numbered item`() {
        assertEquals(BlockKind.NUMBERED, blockKindOf("1. warm up"))
        assertEquals(BlockKind.NUMBERED, blockKindOf("2) then work"))
    }

    @Test
    fun `hashes are headings and an angle bracket is a quote`() {
        assertEquals(BlockKind.HEADING, blockKindOf("# Rear delts"))
        assertEquals(BlockKind.SUBHEADING, blockKindOf("## Cues"))
        assertEquals(BlockKind.QUOTE, blockKindOf("> worth rewatching"))
    }

    /** Anything unrecognised has to survive as the prose it already is. */
    @Test
    fun `ordinary text stays a paragraph`() {
        assertEquals(BlockKind.PARAGRAPH, blockKindOf("elbows lead, thumbs down"))
        assertEquals(BlockKind.PARAGRAPH, blockKindOf("3kg is not a list"))
        assertEquals(BlockKind.PARAGRAPH, blockKindOf("#nohash"))
        assertEquals(BlockKind.BLANK, blockKindOf("   "))
    }
}
