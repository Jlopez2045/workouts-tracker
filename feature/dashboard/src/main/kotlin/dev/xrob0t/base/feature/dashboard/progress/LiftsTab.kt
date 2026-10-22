package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.asFineChange
import dev.xrob0t.base.core.designsystem.component.colour
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.BreadthCard
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.DirectionIcon
import dev.xrob0t.base.feature.dashboard.component.colour
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The Lifts tab: is the programme working, what does the log say about it, and
 * which series moved.
 *
 * Laid out as a funnel. The muscle group scopes everything under it. Then the
 * verdict, then the patterns that explain it, then the board's own controls right
 * above the rows they narrow — so nobody wonders whether filtering to "going
 * down" just recounted the programme as a loss.
 */
internal fun LazyListScope.liftsTab(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    if (state.series.isEmpty() && state.group == null) {
        item("idle") {
            EmptyResult(
                headline = stringResource(R.string.progress_no_active),
                modifier = Modifier.padding(vertical = 24.dp).testTag("progress:idle"),
            )
        }
        return
    }
    if (state.groups.size > 1 || state.group != null) {
        item("groups") { GroupChips(state.groups, state.group, actions.onGroupChange) }
    }
    item("breadth") {
        BreadthCard(state.breadth, Modifier.testTag("progress:breadth")) {
            Text(
                text = stringResource(R.string.breadth_explainer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (state.patterns.isNotEmpty()) {
        item("patterns") { PatternsCard(state.patterns, actions.onOpenLift) }
    }
    item("controls") { BoardControls(state, searchText, actions) }
    board(state, actions)
}

private fun LazyListScope.board(state: ProgressUiState, actions: ProgressActions) {
    if (state.shown.isEmpty()) {
        item("no-match") {
            EmptyResult(
                headline = stringResource(R.string.progress_no_match_headline),
                action = stringResource(R.string.progress_clear_filters),
                onAction = actions.onFiltersClear,
                modifier = Modifier.padding(vertical = 24.dp).testTag("progress:no-match"),
            )
        }
        return
    }
    val scale = boardScale(state.shown)
    items(state.shown, key = { "${it.exercise.id.value}:${it.slot}:${it.openedAtUtcMillis}" }) { series ->
        Column(Modifier.animateItem()) {
            BoardRow(series, scale, onClick = { actions.onOpenLift(series.exercise.id) })
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * The board's shared horizontal scale: wide enough for the biggest change and the
 * widest noise band shown, never narrower than ±10%, on round 5% steps.
 */
private fun boardScale(series: List<Series>): Double {
    val widest = series.mapNotNull { it.comparison }.maxOfOrNull { maxOf(abs(it.change), it.threshold) } ?: 0.0
    return maxOf(MIN_SCALE, ceil(widest / SCALE_STEP) * SCALE_STEP)
}

/**
 * The patterns, worst first, each kind once.
 *
 * Grouped because one cause can raise the same flag on twenty lifts — a routine
 * restructured early churns every series in it — and twenty identical rows bury
 * the one flag that is different.
 */
@Composable
private fun PatternsCard(patterns: List<Pattern>, onOpenLift: (ExerciseId) -> Unit) {
    val kinds = remember(patterns) {
        patterns.groupBy { it::class }.values.sortedBy { it.first().tone.ordinal.unaryMinus() }
    }
    DashboardCard(title = stringResource(R.string.patterns_title), modifier = Modifier.testTag("progress:patterns")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            kinds.forEach { group -> PatternGroup(group, onOpenLift) }
        }
    }
}

@Composable
private fun PatternGroup(group: List<Pattern>, onOpenLift: (ExerciseId) -> Unit) {
    var expanded by rememberSaveable(group.first()::class.simpleName) { mutableStateOf(false) }
    val shown = if (expanded) group else group.take(1)

    Column {
        shown.forEach { FindingRow(it, onOpenLift) }
        FindingAction(group.first())
        if (group.size > 1) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    if (expanded) {
                        stringResource(R.string.patterns_fewer)
                    } else {
                        pluralStringResource(R.plurals.patterns_more, group.size - 1, group.size - 1)
                    },
                )
            }
        }
    }
}

/** Which muscles to look at. Scrolls sideways rather than wrapping, so it never pushes the verdict down. */
@Composable
private fun GroupChips(groups: List<MuscleGroup>, selected: MuscleGroup?, onChange: (MuscleGroup?) -> Unit) {
    // The selected group stays offered even when it has gone quiet, so the filter hiding everything can be turned off.
    val offered = (groups + listOfNotNull(selected)).distinct().sortedBy(MuscleGroup::ordinal)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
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

/** The board's cut, heading, order, search and verdict filter — right above what they change. */
@Composable
private fun BoardControls(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExerciseOnlySwitch(state.exerciseOnly, actions.onExerciseOnlyChange, Modifier.testTag("progress:exercise-only"))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.board_count, state.shown.size, state.shown.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SortMenu(state.query.sort, actions.onSortChange)
        }
        // A search box over five rows is furniture; it earns its place past a screenful.
        if (state.series.size > SEARCH_FROM || searchText.isNotEmpty()) SearchField(searchText, actions.onTextChange)
        if (state.counts.size > 1 || state.query.verdict != null) {
            VerdictChips(state.counts, state.query.verdict, actions.onVerdictChange)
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
                    trailingIcon = { if (option == selected) Icon(Icons.Default.Check, contentDescription = null) },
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
        // The board filters as you type; the key only has to put the keyboard away.
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
}

/** The verdicts as filters, each with its count — the summary is the filter. */
@Composable
private fun VerdictChips(counts: Map<Verdict, Int>, selected: Verdict?, onChange: (Verdict?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Verdict.entries.filter { (counts[it] ?: 0) > 0 || it == selected }.forEach { verdict ->
            FilterChip(
                selected = verdict == selected,
                onClick = { onChange(verdict) },
                leadingIcon = { DirectionIcon(verdict) },
                label = {
                    Text(
                        stringResource(
                            R.string.progress_verdict_chip,
                            counts[verdict] ?: 0,
                            stringResource(verdict.labelRes()),
                        ),
                    )
                },
                modifier = Modifier.testTag("progress:verdict:${verdict.name}"),
            )
        }
    }
}

/**
 * One series on the board: what and where on the left, its block change as a dot
 * against its own noise band in the middle, the number on the right.
 */
@Composable
private fun BoardRow(series: Series, scale: Double, onClick: () -> Unit) {
    val open = stringResource(R.string.progress_open_lift, series.exercise.name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = open, onClick = onClick)
            .heightIn(min = ROW_HEIGHT.dp)
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("progress:series:${series.exercise.id.value}:${series.routineName}:${series.slot?.blockIndex}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = series.exercise.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = series.place(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ChangeDot(series, scale)
        ChangeValue(series)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The change in numbers and its verdict in words — the dot beside it is never
 * read on its own. Before there is a change, how far off one is.
 */
@Composable
private fun ChangeValue(series: Series) {
    val comparison = series.comparison
    val toVerdict = series.sessionsToVerdict
    Column(Modifier.width(VALUE_WIDTH.dp), horizontalAlignment = Alignment.End) {
        Text(
            text = when {
                comparison != null -> comparison.change.asFineChange()
                toVerdict != null -> toVerdict.toString()
                else -> "—"
            },
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = when {
                comparison != null -> stringResource(series.verdict.labelRes())
                toVerdict != null -> stringResource(R.string.board_to_go)
                else -> stringResource(R.string.board_no_load)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The block change on the board's shared scale: zero marked, the series' own noise
 * band shaded, the dot outside the band only when the change is real. A change
 * past the edge of the scale sits at the edge.
 */
@Composable
private fun ChangeDot(series: Series, scale: Double) {
    val comparison = series.comparison
    val ink = series.verdict.colour()
    val band = MaterialTheme.colorScheme.primary.copy(alpha = DOT_BAND)
    val zero = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.width(DOT_WIDTH.dp).height(DOT_HEIGHT.dp)) {
        val centre = size.width / 2
        val unit = centre / scale.toFloat()
        drawLine(zero, Offset(centre, 0f), Offset(centre, size.height), 1.dp.toPx())
        if (comparison == null) return@Canvas
        val reach = comparison.threshold.toFloat() * unit
        drawRect(band, Offset(centre - reach, 0f), Size(2 * reach, size.height))
        val x = (centre + comparison.change.toFloat() * unit).coerceIn(0f, size.width)
        drawCircle(ink, radius = DOT_RADIUS.dp.toPx(), center = Offset(x, size.height / 2))
    }
}

private const val SEARCH_FROM = 8
private const val ROW_HEIGHT = 60
private const val VALUE_WIDTH = 72
private const val DOT_WIDTH = 88
private const val DOT_HEIGHT = 20
private const val DOT_RADIUS = 5
private const val DOT_BAND = 0.14f
private const val MIN_SCALE = 0.10
private const val SCALE_STEP = 0.05
