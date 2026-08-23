package dev.xrob0t.base.feature.notes.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.xrob0t.base.feature.notes.ANCHOR
import dev.xrob0t.base.feature.notes.MarkdownLinks
import dev.xrob0t.base.feature.notes.NoteBlock
import dev.xrob0t.base.feature.notes.NoteReadingPosition
import dev.xrob0t.base.feature.notes.NoteRow
import dev.xrob0t.base.feature.notes.NoteSection
import dev.xrob0t.base.feature.notes.R
import dev.xrob0t.base.feature.notes.chainTo
import dev.xrob0t.base.feature.notes.children
import dev.xrob0t.base.feature.notes.collapsibleIds
import dev.xrob0t.base.feature.notes.indexOfKey
import dev.xrob0t.base.feature.notes.noteOutline
import dev.xrob0t.base.feature.notes.noteRows
import dev.xrob0t.base.feature.notes.rememberParsedNote
import dev.xrob0t.base.feature.notes.rowOf
import dev.xrob0t.base.feature.notes.rows

/**
 * The note, read rather than written.
 *
 * Three things make a long note usable here, and all three are the same idea —
 * a document is read by its structure, not by scrolling through it. Its sections
 * **fold**, so the first screen is an outline rather than a wall. The place you
 * stopped is **remembered**, because the reference you were halfway through is
 * why you opened it again. And the controls over the text — jump, hold, drag the
 * side — move by *section*, which is the unit the reader actually thinks in.
 *
 * Text is selectable throughout: a note exists to be quoted somewhere else.
 *
 * @param saved where this note was last left, or null for one never read.
 * @param onLeave called when the screen goes away, with where to come back to.
 */
@Composable
internal fun NoteReader(
    uiState: NoteEditUiState,
    saved: NoteReadingPosition?,
    onRequestPreview: (String) -> Unit,
    onLeave: (NoteReadingPosition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val document = rememberParsedNote(uiState.draft.body)
    if (document == null) {
        Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }

    // Derived once per parse rather than once per recomposition: a note pasted
    // from a reference document is thousands of blocks, and something else on
    // this screen changes every time a link preview arrives.
    val sections = remember(document) { document.children().noteOutline() }

    var expanded by rememberSaveable(sections, stateSaver = ExpansionSaver) {
        mutableStateOf(saved?.expanded ?: sections.initialExpansion())
    }

    val rows = remember(sections, expanded) { sections.rows(expanded) }
    val listState = rememberLazyListState(saved?.row ?: 0, saved?.offset ?: 0)

    val change = rememberExpansionChange(listState, rows, sections) { expanded = it }
    val isAllOpen = expanded.containsAll(sections.collapsibleIds())

    RememberPlace(listState, expanded, uiState.draft.body.length, onLeave)

    var anchor by remember { mutableStateOf<String?>(null) }
    JumpToAnchor(anchor, sections, rows, listState, expanded, onOpen = change, onDone = { anchor = null })

    var peeking by remember { mutableStateOf<NoteSection?>(null) }

    val links = MarkdownLinks(
        titleFor = { url -> uiState.previews[url]?.title },
        onOpen = openLink { anchor = it },
        onPreview = { slug -> peeking = sections.firstOrNull { it.slug == slug } },
    )

    peeking?.let { section ->
        SectionPeek(
            section = section,
            links = links,
            onGo = {
                peeking = null
                anchor = section.slug
            },
            onDismiss = { peeking = null },
        )
    }

    Box(modifier.fillMaxSize()) {
        // Selectable throughout: a note exists to be quoted somewhere else.
        SelectionContainer {
            NotePage(uiState, rows, expanded, links, listState, onRequestPreview) { id ->
                change(expanded.toggled(id))
            }
        }

        NoteScrollControls(
            listState = listState,
            rows = rows,
            isAllOpen = isAllOpen,
            // Open unless everything already is. Keyed on "is anything still
            // closed" rather than "is anything open", because the label says
            // *Open every section* and a control that collapses when it offers
            // to expand is a control nobody presses twice.
            onToggleAll = { change(if (isAllOpen) emptySet() else sections.collapsibleIds()) },
        )
    }
}

@Composable
@Suppress("LongParameterList") // The page is what it draws: state in, rows out.
private fun NotePage(
    uiState: NoteEditUiState,
    rows: List<NoteRow>,
    expanded: Set<Int>,
    links: MarkdownLinks,
    listState: LazyListState,
    onRequestPreview: (String) -> Unit,
    onToggle: (Int) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = READER_BOTTOM.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { NoteHeading(uiState.draft.title) }

        noteRows(rows, expanded, links, onToggle)

        item { LinkPreviews(uiState, onRequestPreview) }
        item { ReadOnlyChips(uiState) }
    }
}

/**
 * Changes what is open without moving the page under the reader.
 *
 * Opening or closing a section rewrites the whole list of rows, and everything
 * below the change moves — including whatever was being read. The row at the top
 * of the screen is remembered across the change and put back where it was, so
 * "open everything" leaves you where you were rather than at whatever now
 * happens to occupy that pixel.
 */
@Composable
private fun rememberExpansionChange(
    listState: LazyListState,
    rows: List<NoteRow>,
    sections: List<NoteSection>,
    onChange: (Set<Int>) -> Unit,
): (Set<Int>) -> Unit {
    var keepAt by remember { mutableStateOf<ReadingAnchor?>(null) }
    val change by rememberUpdatedState(onChange)

    LaunchedEffect(rows) {
        val anchor = keepAt ?: return@LaunchedEffect
        keepAt = null

        // After the list has measured the new rows, not before. Opening every
        // section of a long note replaces nine rows with thousands, and a scroll
        // aimed at a list that has not been laid out yet is a scroll the next
        // layout throws away — which is how "open everything" used to land the
        // reader back at the top of the note.
        withFrameNanos { }

        rows.indexOfKey(anchor.key, sections)
            .takeIf { it >= 0 }
            ?.let { listState.scrollToItem(it + LEADING_ROWS, anchor.offset) }
    }

    return { next ->
        keepAt = listState.topRow()
        change(next)
    }
}

/** The row the reader was looking at, and how far into it the screen began. */
private data class ReadingAnchor(val key: String, val offset: Int)

/** The topmost row on screen, by the key that survives the list being rebuilt. */
private fun LazyListState.topRow(): ReadingAnchor? = layoutInfo.visibleItemsInfo
    .firstOrNull { it.key is String }
    ?.let { ReadingAnchor(it.key as String, firstVisibleItemScrollOffset) }

/**
 * Hands back where the reader got to: as the screen goes away, and again
 * whenever the app does.
 *
 * Both, because leaving a screen and leaving the app are different exits and
 * only one of them is guaranteed to run. A process killed in the background
 * never disposes anything, and "I was reading that on the train" is exactly the
 * case where the app has been away long enough to be killed — so the position is
 * also written at `ON_STOP`, which Android does promise before it takes the
 * process away.
 *
 * Read at the moment of leaving rather than composed with: nothing on screen
 * depends on where the user will end up, and reading a scroll position as state
 * would recompose the whole note on every pixel of every scroll.
 */
@Composable
private fun RememberPlace(
    listState: LazyListState,
    expanded: Set<Int>,
    fingerprint: Int,
    onLeave: (NoteReadingPosition) -> Unit,
) {
    val leaving by rememberUpdatedState(onLeave)
    val open by rememberUpdatedState(expanded)

    val place = {
        leaving(
            NoteReadingPosition(
                row = listState.firstVisibleItemIndex,
                offset = listState.firstVisibleItemScrollOffset,
                expanded = open,
                fingerprint = fingerprint,
            ),
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { place() }
    DisposableEffect(Unit) { onDispose { place() } }
}

/**
 * Follows a link into the note itself.
 *
 * Two passes, deliberately: a heading inside a closed section has no row to
 * scroll to, so the way to it is opened first and the scroll follows once the
 * rows have been rebuilt around it.
 */
@Composable
@Suppress("LongParameterList") // Each one is state the jump has to see to land.
private fun JumpToAnchor(
    anchor: String?,
    sections: List<NoteSection>,
    rows: List<NoteRow>,
    listState: LazyListState,
    expanded: Set<Int>,
    onOpen: (Set<Int>) -> Unit,
    onDone: () -> Unit,
) {
    LaunchedEffect(anchor, rows) {
        val slug = anchor ?: return@LaunchedEffect

        // An anchor naming a heading that is not there resolves to nothing,
        // which is the honest answer.
        val target = sections.firstOrNull { it.slug == slug } ?: return@LaunchedEffect onDone()

        val chain = sections.chainTo(target.id)
        if (!expanded.containsAll(chain)) return@LaunchedEffect onOpen(expanded + chain)

        rows.rowOf(target.id).takeIf { it >= 0 }?.let { listState.animateScrollToItem(it + LEADING_ROWS) }
        onDone()
    }
}

/**
 * A look at where a link goes, without going there.
 *
 * A reference note is mostly links into itself, and following one costs the
 * reader their place — you jump, read a line, and then have to find your way
 * back. The section arrives from the bottom instead, in full and scrollable, so
 * the answer can be as long as it needs to be; the page underneath never moved,
 * and dismissing the sheet is the whole of going back. If it turns out to be
 * where you wanted to be after all, one tap takes you there properly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionPeek(section: NoteSection, links: MarkdownLinks, onGo: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("note:peek"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        ) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            TextButton(onClick = onGo) { Text(stringResource(R.string.note_preview_go)) }
        }

        // Lazy, and every block of it: a peeked section can be a whole chapter,
        // and the reason for a sheet rather than a dialog is that reading it is
        // scrolling rather than glancing.
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            items(section.blocks) { block -> NoteBlock(block, links) }
        }
    }
}

/**
 * What is open the first time a note is read.
 *
 * Closed, so a long note opens as its own table of contents — that is the point
 * of folding it. The exception is a note with a single section, where folding it
 * hides the whole note behind one tap and shows an outline of one line: there is
 * nothing to navigate, so there is nothing to fold.
 */
private fun List<NoteSection>.initialExpansion(): Set<Int> =
    collapsibleIds().takeIf { it.size <= LONE_SECTION }.orEmpty()

private fun Set<Int>.toggled(id: Int): Set<Int> = if (id in this) this - id else this + id

/**
 * What a tapped link does: an anchor moves within the note, anything else leaves.
 *
 * The renderer deliberately does not decide — see [MarkdownLinks].
 */
@Composable
private fun openLink(onAnchor: (String) -> Unit): (String) -> Unit {
    val uriHandler = LocalUriHandler.current

    return { destination ->
        if (destination.startsWith(ANCHOR)) {
            // An anchor naming a heading that is not there resolves to nothing,
            // which is the honest answer; handing it to the browser would open a
            // search for "#glossary".
            onAnchor(destination.removePrefix(ANCHOR))
        } else {
            // Not every scheme has something installed to receive it.
            runCatching { uriHandler.openUri(destination) }
        }
    }
}

private val ExpansionSaver = Saver<Set<Int>, ArrayList<Int>>(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

/** The title, which every row index has to step over. */
private const val LEADING_ROWS = 1
private const val LONE_SECTION = 1
private const val READER_BOTTOM = 24
