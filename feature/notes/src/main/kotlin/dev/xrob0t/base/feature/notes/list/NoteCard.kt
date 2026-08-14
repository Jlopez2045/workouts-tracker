package dev.xrob0t.base.feature.notes.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.feature.notes.R

/**
 * A note as a card.
 *
 * Three lines of the note itself, because a title alone is not how anyone
 * recognises their own writing — the first sentence is. Everything below it is
 * metadata the eye can skip: what it is about, and what it links to.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoteCard(note: Note, exerciseNames: (ExerciseId) -> String, onOpen: () -> Unit, onTogglePin: () -> Unit) {
    // Both of these scan the note's text, and a LazyColumn recomposes its rows
    // constantly — so they are derived once per note rather than per frame.
    val summary = remember(note) { note.summary }
    val linkCount = remember(note) { note.links.size }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpen)
            .padding(16.dp)
            .testTag("notes:card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Header(note, onTogglePin)

        if (summary.isNotBlank()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = SUMMARY_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val exercises = note.exerciseIds.map(exerciseNames).filter(String::isNotBlank)

        if (note.tags.isNotEmpty() || exercises.isNotEmpty() || linkCount > 0) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                note.tags.sorted().forEach { TagChip(it) }
                exercises.forEach { ExerciseChip(it) }
                if (linkCount > 0) LinkCount(linkCount)
            }
        }
    }
}

@Composable
private fun Header(note: Note, onTogglePin: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = note.title.ifBlank { stringResource(R.string.notes_untitled) },
            style = MaterialTheme.typography.titleMedium,
            color =
            if (note.title.isBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        // Pinning is one tap on the card itself: a note you are working from
        // this week should not need a menu to keep at the top.
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = stringResource(if (note.isPinned) R.string.notes_unpin else R.string.notes_pin),
            tint =
            if (note.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onTogglePin)
                .padding(6.dp)
                .size(PIN_SIZE.dp)
                .testTag("notes:pin"),
        )
    }
}

/** Tags read as labels, exercises as references — different shapes, on purpose. */
@Composable
private fun TagChip(tag: String) {
    Text(
        text = tag,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun ExerciseChip(name: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Box(
            Modifier
                .size(DOT.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
private fun LinkCount(count: Int) {
    Text(
        text = pluralStringResource(R.plurals.notes_link_count, count, count),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
    )
}

private const val SUMMARY_LINES = 3
private const val PIN_SIZE = 18
private const val DOT = 5
