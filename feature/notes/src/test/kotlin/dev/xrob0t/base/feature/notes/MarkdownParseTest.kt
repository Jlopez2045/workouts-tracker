package dev.xrob0t.base.feature.notes

import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Heading
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.ThematicBreak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The constructs a pasted reference document actually contains. The old
 * line-at-a-time renderer handled four of these and printed the rest as the
 * literal characters people had typed.
 */
class MarkdownParseTest {
    private inline fun <reified T : Node> parseFinds(markdown: String): Boolean =
        parseMarkdown(markdown).flatten().any { it is T }

    private fun Node.flatten(): List<Node> = listOf(this) + children().flatMap { it.flatten() }

    @Test
    fun `headings run to six levels`() {
        val levels = mutableListOf<Int>()
        fun walk(node: Node) {
            if (node is Heading) levels += node.level
            node.children().forEach(::walk)
        }
        walk(parseMarkdown("# a\n\n## b\n\n### c\n\n#### d\n\n##### e\n\n###### f"))

        assertEquals(listOf(1, 2, 3, 4, 5, 6), levels)
    }

    @Test
    fun `a table is a block, not five lines of pipes`() {
        val table = "| Variable | Notes |\n|---|---|\n| Load | Most obvious |\n| Reps | Cheap |"

        assertTrue(parseFinds<TableBlock>(table))
        assertTrue(parseFinds<TableCell>(table))
    }

    @Test
    fun `a written link keeps its own words`() {
        val document = parseMarkdown("see [the load page](#load) for more")
        var destination: String? = null
        fun walk(node: Node) {
            if (node is Link) destination = node.destination
            node.children().forEach(::walk)
        }
        walk(document)

        assertEquals("#load", destination)
    }

    @Test
    fun `fenced code is not interpreted`() {
        val fenced = "```\n# not a heading\n**not bold**\n```"

        assertTrue(parseFinds<FencedCodeBlock>(fenced))
        assertTrue("the fence must swallow its contents", !parseFinds<Heading>(fenced))
        assertTrue(!parseFinds<StrongEmphasis>(fenced))
    }

    @Test
    fun `the rest of the vocabulary parses`() {
        assertTrue(parseFinds<ThematicBreak>("a\n\n---\n\nb"))
        assertTrue(parseFinds<BlockQuote>("> quoted"))
        assertTrue(parseFinds<BulletList>("- one\n- two"))
        assertTrue(parseFinds<OrderedList>("1. one\n2. two"))
        assertTrue(parseFinds<Code>("an `inline` span"))
        assertTrue(parseFinds<Strikethrough>("~~gone~~"))
        assertTrue(parseFinds<Emphasis>("_italic_"))
        assertTrue(parseFinds<StrongEmphasis>("__bold__"))
    }

    /** Underscore emphasis and `***both***` were mangled by the old regexes. */
    @Test
    fun `emphasis follows the spec rather than a regex`() {
        assertTrue(parseFinds<Emphasis>("***both***"))
        assertTrue(parseFinds<StrongEmphasis>("***both***"))
        // Intra-word underscores are not emphasis, which is why snake_case_names
        // used to come out italic with the middle eaten.
        assertTrue(!parseFinds<Emphasis>("snake_case_name"))
    }

    /** Nesting is a tree, and the renderer walks it as one. */
    @Test
    fun `lists nest`() {
        val nested = parseMarkdown("- outer\n  - inner")
        var depth = 0
        fun walk(node: Node, level: Int) {
            if (node is BulletList) depth = maxOf(depth, level + 1)
            node.children().forEach { walk(it, if (node is BulletList) level + 1 else level) }
        }
        walk(nested, 0)

        assertEquals(2, depth)
    }

    /** A bare URL is how a link gets into a note in practice. */
    @Test
    fun `a pasted url becomes a link`() {
        assertTrue(parseFinds<Link>("watch https://example.com/x tonight"))
    }

    /**
     * A long reference note is mostly links into itself, and those are the ones
     * no browser can help with — so the heading they name has to be findable.
     */
    @Test
    fun `headings are found by anchor`() {
        val sections = parseMarkdown("# First\n\ntext\n\n## Load and Reps\n\nmore").children().noteOutline()

        assertEquals(listOf("first", "load-and-reps"), sections.map(NoteSection::slug))
    }

    /** Glossary headings are written already in slug form, and must match themselves. */
    @Test
    fun `a slug heading is its own anchor`() {
        val sections = parseMarkdown("## progressive-overload").children().noteOutline()

        assertEquals("progressive-overload", sections.single().slug)
    }

    @Test
    fun `punctuation in a heading is dropped, not hyphenated`() {
        val sections = parseMarkdown("## Alpert's limit (2005)").children().noteOutline()

        assertEquals("alperts-limit-2005", sections.single().slug)
    }
}
