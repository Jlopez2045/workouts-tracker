package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Every empty state on these screens is caused by a filter, so every one of
 * them carries the way out — a dead end with only an explanation leaves the user
 * to work out which of five controls to undo.
 */
@Composable
internal fun EmptyResult(headline: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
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
        TextButton(onClick = onAction) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackTopBar(title: String, onBack: () -> Unit) {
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
    )
}

private const val HEADLINE_MIN = 20
