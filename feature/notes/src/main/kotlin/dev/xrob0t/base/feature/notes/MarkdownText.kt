package dev.xrob0t.base.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A note, rendered.
 *
 * Block layout is done with real layout — an indent is padding, a quote's rule
 * is a box — rather than with characters faked into the string. Selecting the
 * text then copies the words rather than the decoration.
 *
 * @param titleFor what a link's page calls itself, when that is known. A pasted
 *   URL is an address in the middle of a sentence; the title is what the sentence
 *   was trying to say. Null falls back to the address, so a link that has not
 *   been fetched — or cannot be — still reads as the link it is.
 */
@Composable
internal fun MarkdownText(markdown: String, modifier: Modifier = Modifier, titleFor: (String) -> String? = { null }) {
    Column(modifier) {
        markdown.toMarkdownLines(titleFor).forEach { MarkdownBlock(it) }
    }
}

@Composable
private fun MarkdownBlock(line: MarkdownLine) {
    when (line.kind) {
        MarkdownLine.Kind.BLANK -> Box(Modifier.height(BLANK_HEIGHT.dp))

        MarkdownLine.Kind.HEADING ->
            Text(
                text = line.text,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = HEADING_TOP.dp, bottom = BLOCK_GAP.dp),
            )

        MarkdownLine.Kind.SUBHEADING ->
            Text(
                text = line.text,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = HEADING_TOP.dp, bottom = BLOCK_GAP.dp),
            )

        MarkdownLine.Kind.QUOTE -> Quote(line)

        MarkdownLine.Kind.BULLET -> ListItem(line, "•")

        MarkdownLine.Kind.NUMBERED -> ListItem(line, "–")

        MarkdownLine.Kind.PARAGRAPH ->
            Text(
                text = line.text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(vertical = LINE_GAP.dp),
            )
    }
}

/**
 * A hanging indent, so a bullet that wraps lines up under its own text rather
 * than under its marker — the difference between a list and a paragraph with a
 * dot in front of it.
 */
@Composable
private fun ListItem(line: MarkdownLine, marker: String) {
    Row(Modifier.padding(start = (line.indent * INDENT_STEP).dp, top = LINE_GAP.dp, bottom = LINE_GAP.dp)) {
        Text(
            text = marker,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(MARKER_WIDTH.dp),
        )
        Text(text = line.text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Quote(line: MarkdownLine) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = LINE_GAP.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .padding(vertical = 8.dp, horizontal = 10.dp),
    ) {
        Box(
            Modifier
                .width(RULE_WIDTH.dp)
                .height(RULE_HEIGHT.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
        )
        Text(
            text = line.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

private const val BLANK_HEIGHT = 8
private const val BLOCK_GAP = 2
private const val HEADING_TOP = 10
private const val LINE_GAP = 3
private const val INDENT_STEP = 16
private const val MARKER_WIDTH = 18
private const val RULE_WIDTH = 3
private const val RULE_HEIGHT = 18
