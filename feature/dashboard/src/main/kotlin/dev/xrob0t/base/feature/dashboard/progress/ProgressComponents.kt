package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.xrob0t.base.core.designsystem.component.ToneDot
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.feature.dashboard.R

/**
 * How far back to look, as one segmented control.
 *
 * Segments rather than chips: the five options are one choice, exactly one is
 * always on, and a segmented row says both of those things before it is
 * touched. Short labels — "3M", "1Y" — because five full phrases do not fit a
 * phone's width, with the full phrase given to the screen reader.
 */
@Composable
internal fun RangeSelector(selected: ProgressRange, onChange: (ProgressRange) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        ProgressRange.entries.forEachIndexed { index, range ->
            val spoken = stringResource(range.spokenRes())
            SegmentedButton(
                selected = range == selected,
                onClick = { onChange(range) },
                shape = SegmentedButtonDefaults.itemShape(index, ProgressRange.entries.size),
                // No check mark: on five narrow segments it pushed the label out
                // of the one that is selected, which is the one being read.
                icon = {},
                label = { Text(stringResource(range.labelRes()), maxLines = 1) },
                modifier = Modifier
                    .semantics { contentDescription = spoken }
                    .testTag("progress:range:${range.name}"),
            )
        }
    }
}

/**
 * The number a card leads with, and what it is the number *of*.
 *
 * It follows the finger: while the chart below is pressed it shows the pressed
 * day, and on release it goes back to the latest. One place to read a value,
 * and always above the thumb rather than under it.
 */
@Composable
internal fun Headline(value: String, caption: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            // The display face, proportional figures: a hero number set in the
            // monospace reads as a table cell.
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            // Shrinks rather than clips: "12,450 kg × reps" is wider than a phone
            // at display size, and a cut-off numeral is a different number.
            autoSize = TextAutoSize.StepBased(
                minFontSize = HEADLINE_MIN.sp,
                maxFontSize = MaterialTheme.typography.displaySmall.fontSize,
            ),
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * An empty result that says why, and offers the one tap that fixes it.
 *
 * An empty state caused by a filter always carries the way out — a dead end with
 * only an explanation leaves the user to work out which of five controls to
 * undo. One with nothing to undo, such as no lift trained lately, has no button.
 */
@Composable
internal fun EmptyResult(
    headline: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        action?.let { TextButton(onClick = onAction) { Text(it) } }
    }
}

/**
 * Whether each exercise is drawn as one line, every slot and card pooled, instead
 * of a line per slot. The sentence under it says what the current choice costs,
 * so the pooled line is never read as the strict one.
 */
@Composable
internal fun ExerciseOnlySwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH.dp)
            // One target for the words and the switch, as in settings.
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.progress_exercise_only),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    if (checked) R.string.progress_exercise_only_on else R.string.progress_exercise_only_off,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // null: the row owns the click and the semantics.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * One finding as a row: its tone, the sentence, and — when it is about one
 * exercise and there is somewhere to open — the way there. The whole row is the
 * target, 48 dp, with a chevron so it reads as one, and a screen reader hears
 * where it goes.
 */
@Composable
internal fun FindingRow(pattern: Pattern, onOpenLift: ((ExerciseId) -> Unit)? = null) {
    val exercise = pattern.exercise
    val open = if (exercise != null && onOpenLift != null) ({ onOpenLift(exercise.id) }) else null
    val label = exercise?.let { stringResource(R.string.progress_open_lift, it.name) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH.dp)
            .then(open?.let { Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = it) } ?: Modifier)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToneDot(pattern.tone)
        Text(
            text = pattern.title(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (open != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What to do about a finding, under its sentence and level with it. */
@Composable
internal fun FindingAction(pattern: Pattern) {
    Text(
        text = stringResource(pattern.actionRes()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = ACTION_INDENT.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        // Pushed, not a tab: without an explicit arrow the only way out is the
        // system gesture, which is not an affordance.
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("progress:back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.progress_back))
            }
        },
        actions = actions,
    )
}

private const val HEADLINE_MIN = 20
private const val MIN_TOUCH = 48

/** The tone dot and the gap after it, so an action lines up with the sentence above. */
private const val ACTION_INDENT = 20
