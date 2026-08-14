package dev.xrob0t.base.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arithmetic behind the live formatting.
 *
 * Worth testing on its own because it is the part that breaks editors: a range
 * off by one paints the wrong character, and a range past the end takes the
 * whole field down on the next keystroke.
 */
class HighlightTest {
    @Test
    fun `bold styles the word and dims the asterisks`() {
        val text = "a **b** c"

        val bold = text.highlights().single { it.kind == Highlight.Kind.BOLD }
        assertEquals("b", text.substring(bold.range))

        val markers = text.highlights().filter { it.kind == Highlight.Kind.MARKER }
        assertEquals(listOf("**", "**"), markers.map { text.substring(it.range) })
    }

    @Test
    fun `a heading dims its hashes and enlarges the rest of the line`() {
        val text = "# Rear delts"

        val heading = text.highlights().single { it.kind == Highlight.Kind.HEADING }
        assertEquals("Rear delts", text.substring(heading.range))
        assertEquals("# ", text.substring(text.highlights().first { it.kind == Highlight.Kind.MARKER }.range))
    }

    /** Every later line is offset by the ones above it — the easiest thing to get wrong. */
    @Test
    fun `ranges are absolute across lines`() {
        val text = "one\n- two\n**three**"

        val bold = text.highlights().single { it.kind == Highlight.Kind.BOLD }
        assertEquals("three", text.substring(bold.range))

        val bullet = text.highlights().first { it.kind == Highlight.Kind.MARKER }
        assertEquals("- ", text.substring(bullet.range))
    }

    @Test
    fun `a link is styled without its trailing full stop`() {
        val text = "see https://a.com/b."

        val link = text.highlights().single { it.kind == Highlight.Kind.LINK }
        assertEquals("https://a.com/b", text.substring(link.range))
    }

    /** The invariant the visual transformation depends on. */
    @Test
    fun `no range ever runs past the end of the text`() {
        val texts = listOf("", "*", "**", "# ", "- ", "~~a", "> ", "**a**\n## b\nhttps://c.com", "   ")

        texts.forEach { text ->
            text.highlights().forEach { highlight ->
                assertTrue(
                    "range ${highlight.range} escapes \"$text\"",
                    highlight.range.first >= 0 && highlight.range.last < text.length,
                )
            }
        }
    }

    /** The read view drops the marker and the editor dims it — from one answer. */
    @Test
    fun `both views agree on where a marker ends`() {
        val lines = listOf("# a", "## b", "> c", "- d", "  * e", "1. f", "2) g", "plain")

        lines.forEach { line ->
            val marker = markerLengthOf(line)
            val dimmed = line.highlights().firstOrNull { it.kind == Highlight.Kind.MARKER }

            assertEquals(
                "marker length disagrees for \"$line\"",
                marker,
                dimmed?.let { it.range.last - it.range.first + 1 } ?: 0,
            )
        }
    }

    private fun String.substring(range: IntRange) = substring(range.first, range.last + 1)
}
