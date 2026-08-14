package dev.xrob0t.base.feature.notes

import androidx.compose.ui.text.AnnotatedString

/**
 * One rendered line of a note.
 *
 * A note is rendered a line at a time rather than as one long string, because
 * the block matters as much as the words: a heading needs its own size, a bullet
 * needs a hanging indent, and a quote needs a rule down its left. Flattening
 * those into a single [AnnotatedString] would lose all three.
 */
internal data class MarkdownLine(val text: AnnotatedString, val kind: Kind, val indent: Int = 0) {
    enum class Kind { PARAGRAPH, HEADING, SUBHEADING, BULLET, NUMBERED, QUOTE, BLANK }
}
