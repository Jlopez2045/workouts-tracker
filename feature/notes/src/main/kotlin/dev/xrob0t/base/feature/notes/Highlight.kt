package dev.xrob0t.base.feature.notes

import dev.xrob0t.base.core.model.splitLinkPunctuation
import dev.xrob0t.base.core.model.webLinkMatches

/**
 * A range of the note's text and what it should look like while being edited.
 *
 * Ranges rather than a built string, for two reasons. It is a pure function of
 * the text, so the fiddly arithmetic — where a `**` ends, where the third line
 * starts — is testable without a screen. And it keeps the promise the editor
 * depends on: **the characters are never changed, only painted.**
 *
 * That promise is the whole design. A text field that hides its markers has to
 * translate every cursor position between what is stored and what is drawn, and
 * getting that wrong puts the caret in the wrong place, or crashes on the next
 * keystroke. Leaving the marks visible and dimming them keeps the mapping the
 * identity, and the marks are how you edit them anyway.
 */
internal data class Highlight(val range: IntRange, val kind: Kind) {
    enum class Kind {
        /** The `**`, `#` or `- ` itself: still there, pushed into the background. */
        MARKER,
        BOLD,
        ITALIC,
        STRIKE,
        HEADING,
        SUBHEADING,
        QUOTE,
        LINK,
    }
}

/**
 * Everything worth painting in a note being edited, in document order.
 *
 * Block marks first, then the inline ones, then links — later ranges are drawn
 * over earlier ones, so a bold word inside a heading keeps both.
 */
internal fun String.highlights(): List<Highlight> {
    val found = mutableListOf<Highlight>()
    var offset = 0

    lineSequence().forEach { line ->
        found += line.blockHighlights(offset)
        found += line.inlineHighlights(offset)
        found += line.linkHighlights(offset)
        // +1 for the newline that `lineSequence` consumed.
        offset += line.length + 1
    }
    return found
}

/** The marker at the head of the line, and what it does to the rest of it. */
private fun String.blockHighlights(offset: Int): List<Highlight> {
    val marker = markerLengthOf(this)
    if (marker == 0) return emptyList()

    val body = offset + marker until offset + length
    val kind = when (blockKindOf(this)) {
        MarkdownLine.Kind.HEADING -> Highlight.Kind.HEADING
        MarkdownLine.Kind.SUBHEADING -> Highlight.Kind.SUBHEADING
        MarkdownLine.Kind.QUOTE -> Highlight.Kind.QUOTE
        else -> null
    }

    return listOfNotNull(
        Highlight(offset until offset + marker, Highlight.Kind.MARKER),
        kind?.takeIf { !body.isEmpty() }?.let { Highlight(body, it) },
    )
}

/**
 * `**bold**` paints the word bold and the asterisks grey.
 *
 * Dimming the delimiters rather than hiding them is what makes the field read as
 * formatted while staying honestly editable: you can still see, and delete, the
 * marks you typed.
 */
private fun String.inlineHighlights(offset: Int): List<Highlight> = INLINE_MARKS.flatMap { (pattern, kind) ->
    pattern.findAll(this).flatMap { match ->
        val inner = match.groups[1]?.range ?: return@flatMap emptySequence()

        sequenceOf(
            Highlight(offset + match.range.first until offset + inner.first, Highlight.Kind.MARKER),
            Highlight(offset + inner.first..offset + inner.last, kind),
            Highlight(offset + inner.last + 1..offset + match.range.last, Highlight.Kind.MARKER),
        ).filterNot { it.range.isEmpty() }
    }
}

private fun String.linkHighlights(offset: Int): List<Highlight> = webLinkMatches()
    .map { match -> match.value.splitLinkPunctuation().first to match.range.first }
    .filter { (link, _) -> link.isNotEmpty() }
    .map { (link, start) -> Highlight(offset + start until offset + start + link.length, Highlight.Kind.LINK) }
    .toList()

private val INLINE_MARKS = listOf(
    BOLD to Highlight.Kind.BOLD,
    ITALIC to Highlight.Kind.ITALIC,
    STRIKE to Highlight.Kind.STRIKE,
)
