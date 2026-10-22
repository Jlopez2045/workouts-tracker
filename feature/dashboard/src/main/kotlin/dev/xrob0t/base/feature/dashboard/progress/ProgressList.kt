package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.designsystem.theme.NumberStyle
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.DirectionIcon
import dev.xrob0t.base.feature.dashboard.component.Sparkline
import dev.xrob0t.base.feature.dashboard.component.colour

/**
 * Which muscles to look at. Scrolls sideways rather than wrapping: a filter row
 * that grows a second line pushes the chart it scopes off the first screen.
 */
@Composable
internal fun GroupChips(groups: List<MuscleGroup>, selected: MuscleGroup?, onChange: (MuscleGroup?) -> Unit) {
    // The selected group stays offered even when a narrower range has none of
    // it, so the filter hiding everything can still be seen and turned off.
    val offered = (groups + listOfNotNull(selected)).distinct().sortedBy(MuscleGroup::ordinal)

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onChange(null) },
            label = { Text(stringResource(R.string.progress_group_all)) },
        )
        offered.forEach { group ->
            FilterChip(
                selected = group == selected,
                onClick = { onChange(group) },
                label = { Text(stringResource(group.labelRes())) },
                modifier = Modifier.testTag("progress:group:${group.name}"),
            )
        }
    }
}

/**
 * The list's heading, its order, its search, and its verdict filter — right
 * above what they narrow.
 *
 * @param searchText the field's own synchronous text — see [ProgressViewModel.searchText].
 */
@Composable
internal fun ListControls(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.progress_lifts_count, state.shown.size, state.shown.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SortMenu(state.query.sort, actions.onSortChange)
        }

        // A search box over five lifts is furniture; it earns its place once
        // the list is longer than a screen.
        if (state.lifts.size > SEARCH_FROM || searchText.isNotEmpty()) {
            SearchField(searchText, actions.onTextChange)
        }

        if (state.counts.size > 1 || state.query.direction != null) {
            DirectionChips(state.counts, state.query.direction, actions.onDirectionChange)
        }
    }
}

@Composable
private fun SortMenu(selected: LiftSort, onChange: (LiftSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val spoken = stringResource(R.string.progress_sort_spoken, stringResource(selected.labelRes()))

    Box {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = spoken }.testTag("progress:sort"),
        ) {
            Text(stringResource(selected.labelRes()))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            LiftSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes())) },
                    onClick = {
                        onChange(option)
                        open = false
                    },
                    trailingIcon = {
                        if (option == selected) Icon(Icons.Default.Check, contentDescription = null)
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(text: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current

    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().testTag("progress:search"),
        placeholder = { Text(stringResource(R.string.progress_search)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (text.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.progress_search_clear))
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // The list filters as you type; the key only has to put the keyboard away.
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
}

/**
 * The verdicts as filters, each with its count — so the summary *is* the
 * filter, and "3 · no clear change" is the finding and the tap that lists them.
 */
@Composable
private fun DirectionChips(
    counts: Map<Trend.Direction, Int>,
    selected: Trend.Direction?,
    onChange: (Trend.Direction?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Trend.Direction.entries.filter { (counts[it] ?: 0) > 0 || it == selected }.forEach { direction ->
            FilterChip(
                selected = direction == selected,
                onClick = { onChange(direction) },
                leadingIcon = { DirectionIcon(direction) },
                label = { Text("${counts[direction] ?: 0} · ${stringResource(direction.labelRes())}") },
                modifier = Modifier.testTag("progress:direction:${direction.name}"),
            )
        }
    }
}

/**
 * One lift: its name and verdict on the left, its shape and latest value on the
 * right, and a chevron that says the whole row opens.
 */
@Composable
internal fun LiftRow(lift: LiftSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val metric = lift.timeline.primary
    val points = remember(lift) { lift.timeline.points() }
    val days = lift.timeline.days.size
    val open = stringResource(R.string.progress_open_lift, lift.exercise.name)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = open, onClick = onClick)
            .heightIn(min = ROW_HEIGHT.dp)
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("progress:lift:${lift.exercise.id.value}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiftTitle(lift, Modifier.weight(1f))

        Sparkline(points.map { it.value }, lift.trend.direction.colour())

        Column(horizontalAlignment = Alignment.End) {
            Text(metric.format(points.last().value), style = NumberStyle, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = pluralStringResource(R.plurals.progress_sessions, days, days),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The name, and under it the verdict with its arrow. */
@Composable
private fun LiftTitle(lift: LiftSummary, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = lift.exercise.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DirectionIcon(lift.trend.direction, size = SMALL_ICON.dp)
            Text(
                text = verdict(lift),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Going up · +2.5 kg a month" — the verdict, and the rate once there is one worth stating. */
@Composable
private fun verdict(lift: LiftSummary): String {
    val label = stringResource(lift.trend.direction.labelRes())
    return lift.trend.monthly(lift.timeline.primary)?.let { "$label · $it" } ?: label
}

private const val SEARCH_FROM = 6
private const val ROW_HEIGHT = 64
private const val SMALL_ICON = 14
