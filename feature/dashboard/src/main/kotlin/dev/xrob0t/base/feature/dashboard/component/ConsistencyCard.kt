package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.Consistency
import dev.xrob0t.base.feature.dashboard.R

/**
 * Showing up, as a grid of days.
 *
 * The cheapest statistic on the screen and the one that predicts outcomes best.
 * No formula, no assumptions, and the honest first answer when a lifter asks why
 * nothing is moving.
 *
 * Columns are weeks and rows are weekdays, so a fortnight off is a vertical gap
 * you cannot miss, and "I always skip Fridays" is a pale row. Neither pattern is
 * visible in a list of sessions.
 */
@Composable
internal fun ConsistencyCard(consistency: Consistency, modifier: Modifier = Modifier) {
    val accents = LocalTrainingAccents.current
    val weeks = consistency.weeks

    DashboardCard(
        title = stringResource(R.string.dashboard_consistency_title),
        modifier = modifier,
        caption = if (consistency.sessions == 0) {
            stringResource(R.string.dashboard_consistency_none)
        } else {
            pluralStringResource(
                R.plurals.dashboard_consistency_caption,
                consistency.sessions,
                consistency.sessions,
            )
        },
    ) {
        // The columns share the width evenly so twelve weeks fill the card rather
        // than huddling in one corner of it.
        val spoken = pluralStringResource(
            R.plurals.dashboard_consistency_spoken,
            consistency.days.size,
            consistency.trainedDays,
            consistency.days.size,
        )

        Grid(weeks, accents.within, spoken)

        if (consistency.streakWeeks > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.dashboard_consistency_streak,
                    consistency.streakWeeks,
                    consistency.streakWeeks,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val CELL_GAP = 3

/**
 * Columns are weeks and rows are weekdays, so a fortnight off is a vertical gap.
 *
 * Announced as one sentence rather than as eighty-four unnamed boxes, which is
 * what a screen reader was walking through before.
 */
@Composable
private fun Grid(weeks: List<List<Consistency.Day>>, trained: Color, spoken: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(CELL_GAP.dp),
    ) {
        weeks.forEach { week ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CELL_GAP.dp)) {
                week.forEach { day ->
                    val colour = if (day.trained) trained else MaterialTheme.colorScheme.outlineVariant
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(colour)
                            // An untrained cell sat at 1.29:1 against the card, so
                            // the lattice vanished and a gap could not read as one.
                            .border(
                                width = 1.dp,
                                color = if (day.trained) trained else MaterialTheme.colorScheme.outline,
                                shape = MaterialTheme.shapes.extraSmall,
                            ),
                    )
                }
            }
        }
    }
}
