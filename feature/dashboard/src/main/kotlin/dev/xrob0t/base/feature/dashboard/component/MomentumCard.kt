package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.ExerciseProgress
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asChange

/**
 * Whether the lifts are actually moving.
 *
 * The estimate reads the logged RIR, so eight reps with three left is not treated
 * as the same set as eight to failure. Where the log has enough rep variety it
 * also fits the lifter's own load-versus-reps line instead of a textbook
 * constant — but only *sometimes*, so the caption no longer claims otherwise.
 *
 * The flat case is called out in words, and carefully: a four-week estimate
 * carries several percent of error and a lifter progressing normally gains less
 * than that, so the honest statement is "no change this window can detect", not
 * "has not moved".
 */
@Composable
internal fun MomentumCard(
    progress: List<ExerciseProgress>,
    notesFor: (ExerciseProgress) -> Int,
    onOpenNotes: (ExerciseProgress) -> Unit,
    onOpenLift: (ExerciseProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    val plateaus = progress.count(ExerciseProgress::isPlateau)

    DashboardCard(
        title = stringResource(R.string.dashboard_momentum_title),
        modifier = modifier,
        caption = if (plateaus > 0) {
            pluralStringResource(R.plurals.dashboard_momentum_plateau, plateaus, plateaus)
        } else {
            stringResource(R.string.dashboard_momentum_caption)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            progress.forEach { MomentumRow(it, notesFor(it), { onOpenNotes(it) }, { onOpenLift(it) }) }
        }
    }
}

/** The whole row opens the lift's own chart: a sparkline this small is a promise of a bigger one. */
@Composable
private fun MomentumRow(progress: ExerciseProgress, notes: Int, onOpenNotes: () -> Unit, onOpenLift: () -> Unit) {
    val accents = LocalTrainingAccents.current
    val colour = when {
        progress.isPlateau -> accents.over
        (progress.trend ?: 0.0) < 0 -> accents.over
        else -> accents.within
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.progress_open_lift, progress.exercise.name),
                onClick = onOpenLift,
            )
            .testTag("dashboard:momentum:${progress.exercise.id.value}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = progress.exercise.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NoteHint(progress, notes, onOpenNotes)
        }

        Sparkline(progress.series.map { it.kilograms }, colour)

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(R.string.dashboard_kilos, progress.oneRepMax.short()),
                style = NumberStyleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = progress.trend?.asChange() ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = if (progress.trend == null) MaterialTheme.colorScheme.onSurfaceVariant else colour,
            )
        }
    }
}

/**
 * The integration none of the competition can have.
 *
 * A plateau is exactly when you want the cue you wrote down three months ago,
 * and this is the only app in which that cue exists. Shown only when a lift has
 * stalled *and* there is something written about it — a link to nothing is
 * clutter, and a link on a lift that is going fine is a distraction.
 */
@Composable
private fun NoteHint(progress: ExerciseProgress, notes: Int, onOpen: () -> Unit) {
    if (notes == 0 || !progress.isPlateau) return

    Text(
        text = pluralStringResource(R.plurals.dashboard_momentum_notes, notes, notes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        // Was a 15dp-tall link. Anything tappable needs a real target.
        modifier = Modifier
            .clickable(onClick = onOpen)
            .heightIn(min = MIN_TOUCH.dp)
            .padding(top = 10.dp),
    )
}

private const val MIN_TOUCH = 48
