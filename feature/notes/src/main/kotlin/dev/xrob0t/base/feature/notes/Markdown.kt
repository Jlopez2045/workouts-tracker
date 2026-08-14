package dev.xrob0t.base.feature.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import dev.xrob0t.base.core.model.isWebUrl
import dev.xrob0t.base.core.model.splitLinkPunctuation

/**
 * A deliberately small Markdown subset: headings, bullets, numbers, quotes,
 * **bold**, *italic* and ~~strikethrough~~.
 *
 * Small on purpose. This is a text box for training notes, not a document
 * editor: tables, footnotes and nested lists would each need a control in the
 * toolbar and a rule in the renderer, and none of them is how anyone writes down
 * a cue. Anything unrecognised renders as the plain text it already is, which is
 * the property that makes the format safe to type into.
 */
@Composable
internal fun String.toMarkdownLines(titleFor: (String) -> String?): List<MarkdownLine> {
    val accent = MaterialTheme.colorScheme.primary

    return lineSequence().map { raw ->
        val line = raw.trimEnd()
        MarkdownLine(
            text = line.withoutMarker().inlineStyled(accent, titleFor),
            kind = blockKindOf(line),
            indent = indentOf(line),
        )
    }.toList()
}

/**
 * Which kind of block a line is.
 *
 * Split out from the styling so it can be tested without a theme — and so the
 * rules read as one list rather than as a `when` that also builds strings.
 */
internal fun blockKindOf(line: String): MarkdownLine.Kind = when {
    line.isBlank() -> MarkdownLine.Kind.BLANK
    line.startsWith("## ") -> MarkdownLine.Kind.SUBHEADING
    line.startsWith("# ") -> MarkdownLine.Kind.HEADING
    line.startsWith("> ") -> MarkdownLine.Kind.QUOTE
    BULLET.containsMatchIn(line) -> MarkdownLine.Kind.BULLET
    NUMBERED.containsMatchIn(line) -> MarkdownLine.Kind.NUMBERED
    else -> MarkdownLine.Kind.PARAGRAPH
}

/** How deep a list item is nested, in levels of two spaces. */
internal fun indentOf(line: String): Int =
    (line.takeWhile { it == ' ' }.length / SPACES_PER_LEVEL).coerceAtMost(MAX_INDENT)

/**
 * How many characters announce the kind of line this is.
 *
 * The one definition of it. The read view drops them and the editor dims them,
 * and two answers to "where does the marker end" would eventually disagree by a
 * character — a wrongly painted letter in one, a stray `#` in the other.
 */
internal fun markerLengthOf(line: String): Int = when (blockKindOf(line)) {
    MarkdownLine.Kind.SUBHEADING -> "## ".length
    MarkdownLine.Kind.HEADING -> "# ".length
    MarkdownLine.Kind.QUOTE -> "> ".length
    MarkdownLine.Kind.BULLET -> BULLET.find(line)?.value?.length ?: 0
    MarkdownLine.Kind.NUMBERED -> NUMBERED.find(line)?.value?.length ?: 0
    else -> 0
}

/** The line without whatever announced its kind. */
private fun String.withoutMarker(): String = drop(markerLengthOf(this))

/**
 * The spans inside a line.
 *
 * One pass per mark rather than a parser: the marks do not nest in any way worth
 * supporting, and three regexes are easier to be sure of than a state machine.
 */
private fun String.inlineStyled(accent: Color, titleFor: (String) -> String?): AnnotatedString {
    val marks = listOf(
        Mark(BOLD, SpanStyle(fontWeight = FontWeight.Bold)),
        Mark(ITALIC, SpanStyle(fontStyle = FontStyle.Italic)),
        Mark(STRIKE, SpanStyle(textDecoration = TextDecoration.LineThrough)),
        // Last, and styled with nothing: it is here to cut links out into spans
        // of their own so the next step can rewrite them.
        Mark(LINK, SpanStyle()),
    )

    var spans = listOf(Span(this, SpanStyle()))
    marks.forEach { mark -> spans = spans.flatMap { it.split(mark) } }

    return buildAnnotatedString {
        spans.forEach { span ->
            val (link, tail) = span.text.splitLinkPunctuation()
            if (!link.isWebUrl()) {
                withStyleOf(span.style) { append(span.text) }
                return@forEach
            }

            // The page's own name, once it is known. A URL is an address, not a
            // sentence — "A Better Way To Train Rear Delts" is what the line was
            // trying to say, and the address is still there in the text being
            // edited and on the strip below.
            withStyleOf(span.style.copy(color = accent)) { append(titleFor(link) ?: link) }
            if (tail.isNotEmpty()) withStyleOf(span.style) { append(tail) }
        }
    }
}

private inline fun androidx.compose.ui.text.AnnotatedString.Builder.withStyleOf(
    style: SpanStyle,
    block: androidx.compose.ui.text.AnnotatedString.Builder.() -> Unit,
) {
    val index = pushStyle(style)
    block()
    pop(index)
}

/** A run of text and the style accumulated for it so far. */
private data class Span(val text: String, val style: SpanStyle) {
    /** Splits this run wherever [mark] matches, styling the matches. */
    fun split(mark: Mark): List<Span> {
        val matches = mark.pattern.findAll(text).toList()
        if (matches.isEmpty()) return listOf(this)

        val pieces = mutableListOf<Span>()
        var cursor = 0
        matches.forEach { match ->
            if (match.range.first > cursor) {
                pieces += Span(text.substring(cursor, match.range.first), style)
            }
            pieces += Span(match.groupValues[1], style.merge(mark.style))
            cursor = match.range.last + 1
        }
        if (cursor < text.length) pieces += Span(text.substring(cursor), style)
        return pieces
    }
}

private data class Mark(val pattern: Regex, val style: SpanStyle)

private const val SPACES_PER_LEVEL = 2
private const val MAX_INDENT = 3

internal val BOLD = Regex("""\*\*(.+?)\*\*""")
internal val ITALIC = Regex("""(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)""")
internal val STRIKE = Regex("""~~(.+?)~~""")
private val LINK = Regex("""(https?://\S+)""")
internal val BULLET = Regex("""^\s*[-*]\s+""")
internal val NUMBERED = Regex("""^\s*\d+[.)]\s+""")
