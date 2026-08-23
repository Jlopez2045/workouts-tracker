package dev.xrob0t.base.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.parser.Parser

/**
 * Markdown, parsed properly.
 *
 * This used to be four regexes over one line at a time, which covered the marks
 * people type by hand — bold, italic, a bullet, a heading — and silently mangled
 * everything people *paste*. A reference document pasted into a note is mostly
 * links, tables and fenced code, and the line-at-a-time model cannot express any
 * of them: a table is many lines that are one block, and a fenced block is lines
 * that must not be interpreted at all.
 *
 * So the parse is CommonMark's own, plus the GitHub extensions that the same
 * documents always use. The emphasis rules alone — where `*` opens, where it
 * closes, and what `***both***` means — are pages of specification that are not
 * worth reimplementing to get subtly wrong.
 */
private val parser: Parser = Parser.builder()
    .extensions(
        listOf(
            TablesExtension.create(),
            StrikethroughExtension.create(),
            // Bare URLs are how a link gets into a note in practice: pasted from
            // a browser, with no brackets around it.
            AutolinkExtension.create(),
        ),
    )
    .build()

internal fun parseMarkdown(text: String): Node = parser.parse(text)

/**
 * The parsed note, or null while it is still being parsed.
 *
 * Parsing a long note is tree building measured in tens of milliseconds, and
 * done inside composition the frame that shows the note is the frame that waits
 * for it. Off the main thread it costs a spinner on the way in instead, and only
 * on the notes large enough to need one.
 */
@Composable
internal fun rememberParsedNote(text: String): Node? {
    val document by produceState<Node?>(null, text) {
        value = withContext(Dispatchers.Default) { parseMarkdown(text) }
    }
    return document
}

/** The colours the inline styles need, gathered so the builder is not composable. */
internal data class MarkdownPalette(val link: Color, val code: Color, val codeBackground: Color)

/**
 * What the renderer has to ask the screen about links.
 *
 * Bundled rather than passed as two more parameters through every block, the
 * same way this app bundles a screen's callbacks: the pair travels together and
 * neither half means anything without the other.
 *
 * @param titleFor what a link's page calls itself, when known.
 * @param onOpen what to do when one is tapped. The renderer deliberately does
 *   not decide: a `#glossary` link is a move within this note and an `https://`
 *   one leaves the app, and only the screen holding the list can do the first.
 */
@Immutable
internal data class MarkdownLinks(
    val titleFor: (String) -> String? = { null },
    val onOpen: (String) -> Unit = {},
    /** Held rather than tapped, and only for a link into the note itself. */
    val onPreview: (String) -> Unit = {},
)

/** The link under [offset], or null where the words are only words. */
internal fun AnnotatedString.linkAt(offset: Int): String? =
    getLinkAnnotations(offset, offset).firstOrNull()?.item?.let { it as? LinkAnnotation.Url }?.url

/**
 * The spans inside one block.
 *
 * A link title is applied only where the link's text *is* its address: a pasted
 * URL is an address in the middle of a sentence, and the title is what the
 * sentence was trying to say. A `[written](link)` already says what it means, so
 * its own words are kept.
 */
internal fun Node.inlineText(palette: MarkdownPalette, links: MarkdownLinks): AnnotatedString =
    buildAnnotatedString { appendInline(this@inlineText, palette, links) }

private fun AnnotatedString.Builder.appendInline(parent: Node, palette: MarkdownPalette, links: MarkdownLinks) {
    var cursor = parent.firstChild
    while (cursor != null) {
        when (val node = cursor) {
            is Text -> append(node.literal)

            is Emphasis -> styled(SpanStyle(fontStyle = FontStyle.Italic), node, palette, links)

            is StrongEmphasis -> styled(SpanStyle(fontWeight = FontWeight.Bold), node, palette, links)

            is Strikethrough ->
                styled(SpanStyle(textDecoration = TextDecoration.LineThrough), node, palette, links)

            // Code spans have no children: their content is literal by
            // definition, which is the whole point of them.
            is Code ->
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = palette.code,
                        background = palette.codeBackground,
                    ),
                ) { append(node.literal) }

            is Link -> appendLink(node, palette, links)

            // No image loading in a training note, so the alt text is the
            // content — silently dropping it would lose the only words there.
            is Image -> appendInline(node, palette, links)

            // A newline inside a paragraph is a wrap, not a break. Joining with
            // a space is what lets a hard-wrapped source file read as prose.
            is SoftLineBreak -> append(' ')

            is HardLineBreak -> append('\n')

            // Raw HTML cannot be rendered here, and hiding it would delete text
            // the user can see in the editor.
            is HtmlInline -> append(node.literal)

            else -> appendInline(node, palette, links)
        }
        cursor = cursor.next
    }
}

private fun AnnotatedString.Builder.styled(
    style: SpanStyle,
    node: Node,
    palette: MarkdownPalette,
    links: MarkdownLinks,
) {
    val index = pushStyle(style)
    appendInline(node, palette, links)
    pop(index)
}

private fun AnnotatedString.Builder.appendLink(link: Link, palette: MarkdownPalette, links: MarkdownLinks) {
    val destination = link.destination.orEmpty()
    val style = SpanStyle(color = palette.link)
    val written = link.textContent()

    withLink(LinkAnnotation.Url(destination, TextLinkStyles(style = style)) { links.onOpen(destination) }) {
        if (written == destination) {
            append(links.titleFor(destination) ?: destination)
        } else {
            appendInline(link, palette, links)
        }
    }
}

/**
 * The words inside a node, marks and links flattened away.
 *
 * Two callers, one question: whether a link names itself, and what a heading is
 * called in the outline.
 */
internal fun Node.textContent(): String = buildString {
    var child = firstChild
    while (child != null) {
        when (child) {
            is Text -> append(child.literal)
            is Code -> append(child.literal)
            else -> append(child.textContent())
        }
        child = child.next
    }
}

/** What marks a link as pointing into the note itself rather than out of it. */
internal const val ANCHOR = "#"

/**
 * A heading's anchor: what a link into the note itself has to match.
 *
 * A long reference note is mostly links into itself — a glossary term, a section
 * — and those are the ones a browser cannot help with. Slugs are matched the way
 * every renderer agrees on: lowercased, punctuation dropped, spaces hyphenated.
 */
internal fun String.toSlug(): String = lowercase()
    .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
    .trim()
    .replace(' ', '-')

/** Children of a node, as a list — the tree is a sibling chain, which reads badly inline. */
internal fun Node.children(): List<Node> {
    val out = mutableListOf<Node>()
    var child = firstChild
    while (child != null) {
        out += child
        child = child.next
    }
    return out
}
