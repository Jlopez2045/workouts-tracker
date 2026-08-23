package dev.xrob0t.base.feature.notes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.ThematicBreak

/**
 * A note, rendered — emitted into a lazy list rather than returned as one.
 *
 * A pasted reference document is thousands of blocks, and composing all of them
 * to show the first screenful cost about nine seconds of blocked main thread.
 * The blocks are therefore items in the caller's [LazyListScope]: the ones on
 * screen are built and the rest are not. That is also why this is an extension
 * on the scope rather than a composable returning a `Column` — a `LazyColumn`
 * cannot be nested inside a scrolling parent, so laziness has to belong to the
 * screen's own list.
 *
 * Block layout is real layout — an indent is padding, a quote's rule is a box, a
 * table is a grid — rather than characters faked into the string. Selecting the
 * text then copies the words rather than the decoration.
 *
 * @param blocks the parsed note's top-level blocks. Parsed *and* flattened by
 *   the caller: a keystroke in the editor must not reparse the note, and a note
 *   with thousands of blocks must not rebuild the list of them every time
 *   something else on the screen changes.
 * @param links what a link is called, and what to do when one is tapped.
 */
internal fun LazyListScope.markdownBlocks(blocks: List<Node>, links: MarkdownLinks = MarkdownLinks()) {
    items(blocks) { node -> Block(node, links, depth = 0) }
}

@Composable
private fun Blocks(parent: Node, links: MarkdownLinks, depth: Int = 0) {
    parent.children().forEach { Block(it, links, depth) }
}

@Composable
private fun Block(node: Node, links: MarkdownLinks, depth: Int) {
    when (node) {
        is Heading -> HeadingBlock(node, links)

        is Paragraph ->
            InlineText(
                text = node.inline(links),
                style = MaterialTheme.typography.bodyLarge,
                links = links,
                modifier = Modifier.padding(vertical = LINE_GAP.dp),
            )

        is BlockQuote -> QuoteBlock(node, links, depth)

        is BulletList -> ListBlock(node, links, depth, ordered = false)

        is OrderedList -> ListBlock(node, links, depth, ordered = true)

        is FencedCodeBlock -> CodeBlock(node.literal)

        is IndentedCodeBlock -> CodeBlock(node.literal)

        is ThematicBreak ->
            HorizontalDivider(Modifier.padding(vertical = RULE_GAP.dp), color = MaterialTheme.colorScheme.outline)

        is TableBlock -> TableBlockView(node, links)

        // Raw HTML is shown as what it is rather than dropped: the words inside
        // it are still the user's, and they are visible in the editor.
        is HtmlBlock -> CodeBlock(node.literal)

        // Definitions are how reference links work; they render as nothing.
        is LinkReferenceDefinition -> Unit

        else -> Blocks(node, links, depth)
    }
}

@Composable
private fun HeadingBlock(heading: Heading, links: MarkdownLinks) {
    InlineText(
        text = heading.inline(links),
        style = headingStyle(heading.level),
        links = links,
        modifier = Modifier.padding(top = HEADING_TOP.dp, bottom = BLOCK_GAP.dp),
    )
}

/**
 * Inline text, with one gesture the plain composable does not have: **hold a
 * link into the note to see where it goes.**
 *
 * A reference note is full of links to its own sections, and following one costs
 * you your place — you jump, read a line, and then have to find your way back.
 * Peeking answers the question without moving.
 *
 * Written as a hand-rolled gesture rather than `detectTapGestures`, and this is
 * the whole reason it is a composable of its own: that detector claims every
 * touch on every paragraph, which would take text selection with it. This one
 * looks first, and only claims the touch when the finger actually came down on a
 * link into this note — a tap still follows the link, and a long press anywhere
 * else still starts selecting.
 */
@Composable
private fun InlineText(text: AnnotatedString, style: TextStyle, links: MarkdownLinks, modifier: Modifier = Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val peek by rememberUpdatedState(links.onPreview)
    val haptics = LocalHapticFeedback.current

    Text(
        text = text,
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        onTextLayout = { layout = it },
        modifier = modifier.pointerInput(text) {
            awaitEachGesture {
                // Watched ahead of the children, and claimed from none of them
                // unless the hold actually happens. The link's own click handler
                // lives inside this Text, so a tap has to reach it untouched —
                // that is what keeps tapping an anchor a jump, as it always was.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val offset = layout?.getOffsetForPosition(down.position) ?: return@awaitEachGesture
                val anchor = text.linkAt(offset)?.takeIf { it.startsWith(ANCHOR) } ?: return@awaitEachGesture

                // Whether the finger is still down when the long-press timeout
                // passes, asked of the pointer itself rather than of
                // `waitForUpOrCancellation` — that one reports *consumption* as
                // cancellation, and the link handler consumes every tap it
                // handles, so a tap looked exactly like a hold to it.
                val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    false
                } ?: true

                if (!held) return@awaitEachGesture

                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                peek(anchor.removePrefix(ANCHOR))

                // Claimed from here on, so lifting the finger does not also
                // follow the link that was only being looked at.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        },
    )
}

/** One block, for a caller that lays them out itself — the peek sheet does. */
@Composable
internal fun NoteBlock(node: Node, links: MarkdownLinks = MarkdownLinks()) {
    Block(node, links, depth = 0)
}

/**
 * Six levels, and they have to stay distinguishable — a pasted reference
 * document uses four of them to carry its whole structure.
 */
@Composable
private fun headingStyle(level: Int) = when (level) {
    1 -> MaterialTheme.typography.headlineMedium
    2 -> MaterialTheme.typography.titleLarge
    3 -> MaterialTheme.typography.titleMedium
    4 -> MaterialTheme.typography.titleSmall
    else -> MaterialTheme.typography.labelLarge
}

/**
 * The note as an outline: every heading, and the blocks under the open ones.
 *
 * @param rows built by the caller — see [NoteRow] for why the order is decided
 *   before anything is drawn rather than inside this lambda.
 */
internal fun LazyListScope.noteRows(
    rows: List<NoteRow>,
    expanded: Set<Int>,
    links: MarkdownLinks,
    onToggle: (Int) -> Unit,
) {
    items(rows, key = NoteRow::key) { row ->
        when (row) {
            is NoteRow.Head -> SectionHeading(
                section = row.section,
                isOpen = row.section.id in expanded,
                links = links,
                onToggle = { onToggle(row.section.id) },
            )

            is NoteRow.Body -> Block(row.node, links, depth = 0)
        }
    }
}

/**
 * A heading that is also the handle for its section.
 *
 * The whole row is the target rather than the chevron alone: a heading in a
 * closed note is the only thing on screen, and asking a thumb to find a 20dp
 * arrow to open it would be the worst part of the feature. The arrow turns
 * rather than swapping icon, so it reads as the same control in two states.
 */
@Composable
private fun SectionHeading(section: NoteSection, isOpen: Boolean, links: MarkdownLinks, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (isOpen) OPEN_TURN else CLOSED_TURN, label = "section")
    val heading = section.heading ?: return

    val action = stringResource(if (isOpen) R.string.note_section_close else R.string.note_section_open)
    val state = stringResource(if (isOpen) R.string.note_section_opened else R.string.note_section_closed)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = action, onClick = onToggle)
            .padding(start = ((section.level - 1) * NEST_INDENT).dp, top = HEADING_TOP.dp, bottom = BLOCK_GAP.dp)
            .testTag("note:section:${section.id}")
            // Announced as one heading that is open or closed, rather than as an
            // arrow and some text: navigating a long note by headings is exactly
            // what a screen reader user does, and it is what this row is for.
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            },
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(CHEVRON.dp).rotate(turn),
        )

        Text(
            text = heading.inline(links),
            style = headingStyle(heading.level),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/** Pointing along the line when closed, down into it when open. */
private const val CLOSED_TURN = 0f
private const val OPEN_TURN = 90f
private const val CHEVRON = 22
private const val NEST_INDENT = 10

/**
 * A quote, with a rule down its left.
 *
 * Recursive, because quotes nest — and a quoted quote is how a reply is written
 * down, so the rules have to stack visibly rather than flatten into one.
 */
@Composable
private fun QuoteBlock(quote: BlockQuote, links: MarkdownLinks, depth: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = LINE_GAP.dp)
            .height(IntrinsicSize.Min)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .padding(vertical = 6.dp, horizontal = 10.dp),
    ) {
        Box(
            Modifier
                .width(RULE_WIDTH.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
        )
        Column(Modifier.padding(start = 10.dp)) { Blocks(quote, links, depth + 1) }
    }
}

/**
 * A list, with a hanging indent so a wrapped item lines up under its own words
 * rather than under its marker.
 *
 * Nesting is real recursion rather than a counted indent: a list inside a list
 * item is a child in the tree, and rendering it as one is what makes three
 * levels deep come out right without a rule per level.
 */
@Composable
private fun ListBlock(list: Node, links: MarkdownLinks, depth: Int, ordered: Boolean) {
    val start = (list as? OrderedList)?.markerStartNumber ?: 1

    Column(Modifier.padding(start = if (depth == 0) 0.dp else INDENT_STEP.dp)) {
        list.children().filterIsInstance<ListItem>().forEachIndexed { index, item ->
            Row(Modifier.padding(vertical = LINE_GAP.dp)) {
                Text(
                    text = if (ordered) "${start + index}." else BULLETS[depth % BULLETS.size],
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(MARKER_WIDTH.dp).padding(end = 6.dp),
                )
                Column { Blocks(item, links, depth + 1) }
            }
        }
    }
}

/**
 * Code, kept exactly as written.
 *
 * Scrolls sideways rather than wrapping: a wrapped line of code is a different
 * line of code, and the alignment is usually the point.
 */
@Composable
private fun CodeBlock(literal: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = LINE_GAP.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = literal.trimEnd('\n'),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A table.
 *
 * Columns share the width and cells wrap, rather than scrolling sideways. Notes
 * tables are two to four columns of prose, and prose that wraps stays readable
 * where prose you have to drag into view does not.
 */
@Composable
private fun TableBlockView(table: TableBlock, links: MarkdownLinks) {
    val rows = table.children().flatMap { section -> section.children().filterIsInstance<TableRow>() }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = LINE_GAP.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .padding(CELL_PADDING.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        rows.forEachIndexed { index, row ->
            val cells = row.children().filterIsInstance<TableCell>()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CELL_PADDING.dp)) {
                cells.forEach { cell ->
                    InlineText(
                        text = cell.inline(links),
                        // The header names the columns, and a table whose header
                        // reads like its body has to be counted rather than read.
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (cell.isHeader) FontWeight.Bold else null,
                            textAlign = cell.alignment.toTextAlign(),
                        ),
                        links = links,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (index == 0 && rows.size > 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

private fun TableCell.Alignment?.toTextAlign(): TextAlign = when (this) {
    TableCell.Alignment.CENTER -> TextAlign.Center
    TableCell.Alignment.RIGHT -> TextAlign.End
    else -> TextAlign.Start
}

@Composable
private fun Node.inline(links: MarkdownLinks): AnnotatedString {
    val palette = MarkdownPalette(
        link = MaterialTheme.colorScheme.primary,
        code = MaterialTheme.colorScheme.onSurfaceVariant,
        codeBackground = MaterialTheme.colorScheme.surfaceVariant,
    )
    return inlineText(palette, links)
}

private val BULLETS = listOf("•", "◦", "▪")

private const val BLOCK_GAP = 2
private const val HEADING_TOP = 12
private const val LINE_GAP = 3
private const val RULE_GAP = 8
private const val INDENT_STEP = 16
private const val MARKER_WIDTH = 26
private const val RULE_WIDTH = 3
private const val CELL_PADDING = 8
