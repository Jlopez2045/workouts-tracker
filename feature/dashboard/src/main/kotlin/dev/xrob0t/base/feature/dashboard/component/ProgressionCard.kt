package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.feature.dashboard.R

/**
 * The lifts that have earned more weight, before you walk into the gym.
 *
 * The only card here that names an action rather than describing a state, which
 * is why it sits at the top. Everything else on this screen answers "how is it
 * going"; this one answers "what do I do today", and it does it with a specific
 * number rather than an exhortation.
 *
 * The session screen will say the same thing again at each machine, and that is
 * the one that actually changes the weight. This is the version you can read on
 * the bus.
 */
@Composable
internal fun ProgressionCard(
    ready: List<ProgressionReadiness>,
    nameOf: (ExerciseId) -> String,
    modifier: Modifier = Modifier,
) {
    DashboardCard(
        title = stringResource(R.string.dashboard_progression_title),
        modifier = modifier,
        caption = pluralStringResource(R.plurals.dashboard_progression_caption, ready.size, ready.size),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ready.forEach { ReadyRow(it, nameOf(it.exerciseId)) }
        }
    }
}

@Composable
private fun ReadyRow(item: ProgressionReadiness, name: String) {
    val accents = LocalTrainingAccents.current
    val next = requireNotNull(item.next)
    val spoken = stringResource(
        R.string.dashboard_progression_spoken,
        name,
        item.range.min,
        item.range.max,
        next.short(),
    )

    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Filled throughout: this list only holds lifts that topped every set, so
        // the pips are here to match the session screen rather than to carry news.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(item.sets) {
                Box(Modifier.size(PIP.dp).clip(RoundedCornerShape(PIP.dp)).background(accents.within))
            }
        }

        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Text(
            text = stringResource(R.string.dashboard_progression_step, item.weight.short(), next.short()),
            style = NumberStyleSmall,
            color = accents.within,
            maxLines = 1,
        )
    }
}

private const val PIP = 8
