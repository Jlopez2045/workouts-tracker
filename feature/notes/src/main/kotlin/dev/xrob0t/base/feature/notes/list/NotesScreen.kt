package dev.xrob0t.base.feature.notes.list

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.core.model.NoteId
import dev.xrob0t.base.feature.notes.R

/**
 * Everything the user has written, newest first, pinned above that.
 *
 * Search and tags sit above the list rather than behind an icon: a note is only
 * worth writing if it can be found again, and a filter you have to go looking
 * for is one nobody uses. The row of tags doubles as the vocabulary — it shows
 * what has been used, which is how the tagging stays consistent without rules.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotesScreen(
    onOpenNote: (NoteId) -> Unit,
    onNewNote: () -> Unit,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { NotesTopBar(onOpenFile) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewNote,
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.testTag("notes:new"),
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.notes_new))
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            SearchField(uiState.query, viewModel::onQueryChange)

            uiState.exercise?.let { id ->
                ExerciseFilterBanner(uiState.nameOf(id), viewModel::onClearFilters)
            }

            if (uiState.tags.isNotEmpty()) {
                TagFilterRow(uiState.tags, uiState.selectedTags, viewModel::onToggleTag)
            }

            when {
                uiState.isLoading ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                uiState.isEmpty ->
                    EmptyState(
                        headline = stringResource(R.string.notes_empty_headline),
                        action = stringResource(R.string.notes_empty_action),
                        modifier = Modifier.testTag("notes:empty"),
                    )

                uiState.isFilteredEmpty ->
                    EmptyState(
                        headline = stringResource(R.string.notes_no_matches),
                        action = stringResource(R.string.notes_clear_filters),
                        modifier = Modifier.clickable(onClick = viewModel::onClearFilters),
                    )

                else -> NoteList(uiState, onOpenNote, viewModel::onTogglePinned)
            }
        }
    }
}

/**
 * The title, and the one way into this screen that does not start with typing.
 *
 * Opening a file goes through the Storage Access Framework, like the backup
 * import does: the user points at one file, the app never asks for access to
 * storage it does not need, and the grant that comes back is enough to read that
 * file once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesTopBar(onOpenFile: (String) -> Unit) {
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onOpenFile(uri.toString())
    }

    TopAppBar(
        title = { Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.headlineMedium) },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        actions = {
            TextButton(
                onClick = { openFile.launch(NOTE_FILE_MIME_TYPES) },
                modifier = Modifier.testTag("notes:open-file"),
            ) {
                Text(stringResource(R.string.notes_open_file))
            }
        },
    )
}

/**
 * What the picker offers.
 *
 * Every text type is the honest half; `application/octet-stream` is the
 * necessary other. Android's MIME table has no entry for `.md`, so most
 * providers type a Markdown file as a stream of bytes — filtering to text alone
 * would hide exactly the files this button exists to open.
 */
private val NOTE_FILE_MIME_TYPES = arrayOf("text/*", "application/octet-stream")

@Composable
private fun NoteList(uiState: NotesUiState, onOpen: (NoteId) -> Unit, onTogglePin: (Note) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("notes:list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(uiState.visible, key = { it.id.value }) { note ->
            NoteCard(
                note = note,
                exerciseNames = uiState::nameOf,
                onOpen = { onOpen(note.id) },
                onTogglePin = { onTogglePin(note) },
            )
        }
    }
}

/**
 * Why this list is narrower than usual, and how to widen it again.
 *
 * The screen is reachable from a stalled lift on the dashboard, which arrives
 * here already filtered. A filter the user did not set has to announce itself —
 * otherwise the notes they know they wrote are simply missing, and the app looks
 * broken rather than helpful.
 */
@Composable
private fun ExerciseFilterBanner(name: String, onClear: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClear)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("notes:exerciseFilter"),
    ) {
        Text(
            text = stringResource(R.string.notes_about_exercise, name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.notes_clear_filters),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(start = 6.dp).size(14.dp),
        )
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.notes_search)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.notes_clear_search))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("notes:search"),
    )
}

/**
 * The tags actually in use, most-used first.
 *
 * Ordered by use rather than alphabetically because the ones you reach for are
 * the ones you reach for often, and a row you have to scroll defeats the point.
 */
@Composable
private fun TagFilterRow(tags: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth().testTag("notes:tagFilter"),
    ) {
        items(tags, key = { it }) { tag ->
            FilterChip(tag = tag, selected = tag in selected, onClick = { onToggle(tag) })
        }
    }
}

@Composable
private fun FilterChip(tag: String, selected: Boolean, onClick: () -> Unit) {
    val container =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content =
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text = tag, style = MaterialTheme.typography.labelLarge, color = content)
        if (selected) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = content,
                modifier = Modifier.padding(start = 4.dp).size(14.dp),
            )
        }
    }
}
