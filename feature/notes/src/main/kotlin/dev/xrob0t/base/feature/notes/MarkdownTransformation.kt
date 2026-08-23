package dev.xrob0t.base.feature.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

/**
 * Paints the note as it will read, while it is still being written.
 *
 * The characters are untouched — every mark you typed is still on screen, just
 * pushed into the background — so the mapping between what is stored and where
 * the caret sits is the identity. Editors that hide their markers have to
 * translate every offset instead, and when that translation is wrong the caret
 * lands in the wrong place or the next keystroke crashes. This buys most of the
 * benefit for none of that risk.
 *
 * What it deliberately does **not** attempt is block layout: a bullet's hanging
 * indent, a quote's rule, a heading with space around it. Those are layout, and
 * a text field lays out one flowing paragraph. That is what the read view is
 * for, and it is one tap away.
 */
@Composable
internal fun rememberMarkdownTransformation(): VisualTransformation {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = MARKER_ALPHA)

    return remember(accent, muted) { MarkdownTransformation(accent, muted) }
}

private class MarkdownTransformation(private val accent: Color, private val muted: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        // Past a point, painting costs more than it is worth. This runs on every
        // keystroke over the *whole* note — a scan of every line, then a style
        // span for every mark found — and both halves are linear in the length
        // of the note, as is the layout of the styled result. On a pasted
        // reference document that is the difference between typing and waiting.
        // The words are still all there and the read view still renders every
        // one of them; what is dropped is the dimming of the marks.
        if (text.length > HIGHLIGHT_LIMIT) return TransformedText(text, OffsetMapping.Identity)

        return highlighted(text)
    }

    private fun highlighted(text: AnnotatedString): TransformedText = TransformedText(
        text = buildAnnotatedString {
            append(text.text)
            text.text.highlights().forEach { highlight ->
                // A transformation runs on every keystroke; a range that ran off
                // the end would crash the field rather than mis-draw it.
                if (highlight.range.last < text.length) {
                    addStyle(highlight.kind.style(), highlight.range.first, highlight.range.last + 1)
                }
            }
        },
        offsetMapping = OffsetMapping.Identity,
    )

    private fun Highlight.Kind.style(): SpanStyle = when (this) {
        Highlight.Kind.MARKER -> SpanStyle(color = muted)
        Highlight.Kind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
        Highlight.Kind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
        Highlight.Kind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        Highlight.Kind.HEADING -> SpanStyle(fontSize = HEADING_SIZE.em, fontWeight = FontWeight.Bold)
        Highlight.Kind.SUBHEADING -> SpanStyle(fontSize = SUBHEADING_SIZE.em, fontWeight = FontWeight.Bold)
        Highlight.Kind.QUOTE -> SpanStyle(color = muted, fontStyle = FontStyle.Italic)
        Highlight.Kind.LINK -> SpanStyle(color = accent)
    }
}

/**
 * The longest note that is still painted as it is typed.
 *
 * Roughly a long article — beyond it a note is a document being stored rather
 * than a paragraph being composed, and the reading view is the right way to look
 * at one. Editors do the same thing with large files for the same reason.
 */
private const val HIGHLIGHT_LIMIT = 20_000

/** Present but out of the way: readable if you look for it, invisible if you do not. */
private const val MARKER_ALPHA = 0.45f

/** Relative to the body size, so the field still respects the user's font scale. */
private const val HEADING_SIZE = 1.35f
private const val SUBHEADING_SIZE = 1.15f
