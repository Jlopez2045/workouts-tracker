package dev.xrob0t.base.feature.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.model.ProgressionReadiness

/**
 * You topped the range last time, so the weight has already gone up.
 *
 * The point of the whole feature, and the reason it lives *here* rather than at
 * the end of the workout that earned it: noticing has to happen while you are
 * standing at the machine deciding what to load. A congratulation last Tuesday
 * is a nice moment; the number already in the field is the feature.
 *
 * So the increase is the **default**, and keeping last week's weight is the
 * deliberate act. That is the right way round — topping every set is precisely
 * the evidence that the old weight is finished — and it means the common case
 * costs no taps at all.
 *
 * Shown for the partial and under cases too, without a suggestion. "Two of three"
 * is the most common outcome and the one most worth seeing: it says hold the
 * weight and finish the job, which is a real instruction, not an absence of one.
 */
@Composable
internal fun ProgressionBanner(
    progression: ProgressionReadiness?,
    kept: Boolean,
    onKeepPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (progression == null || progression.standing == ProgressionReadiness.Standing.NOT_YET) return

    val ready = progression.isReady && !kept
    val accent = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (ready) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                )
                // A tint alone was a 1.18:1 step off the card, so the banner did
                // not read as a region at all — just loose lines under the RIR
                // row. No fill can fix it: any tint dark enough to reach 3:1
                // pushes its own text below 4.5:1. An outline can, and does.
                .border(
                    width = 1.dp,
                    color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("session:progression"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pips(progression, accent)

                Text(
                    text = progression.headline(kept),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ready) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (ready) KeepWeight(progression.weight.short(), onKeepPrevious)
        }
    }
}

/**
 * One pip per set, filled where the top of the range was reached.
 *
 * A filled disc against a hollow **ring** — shape, not just alpha. A previous
 * version drew both as the same disc at different opacities and claimed in this
 * comment to be doing otherwise: at eight dp a 1.47:1 dot is not a dot, so "two
 * of three" read as "two sets" and the encoding failed silently.
 */
@Composable
private fun Pips(progression: ProgressionReadiness, accent: Color) {
    val spoken = pluralStringResource(
        R.plurals.session_progression_pips,
        progression.sets,
        progression.topped,
        progression.sets,
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
    ) {
        progression.reps.take(MAX_PIPS).forEach { reps ->
            val filled = reps >= progression.range.max
            Box(
                Modifier
                    .size(PIP.dp)
                    .clip(CircleShape)
                    .background(if (filled) accent else Color.Transparent)
                    .border(HOLLOW_STROKE.dp, accent, CircleShape),
            )
        }

        // A ten-set block would otherwise push the sentence beside it to three
        // lines. Past six the count says it better than the dots do.
        if (progression.sets > MAX_PIPS) {
            Text(
                text = stringResource(R.string.session_progression_count, progression.topped, progression.sets),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }
    }
}

@Composable
private fun ProgressionReadiness.headline(kept: Boolean): String = when {
    kept -> stringResource(R.string.session_progression_kept, weight.short())

    isReady -> stringResource(
        R.string.session_progression_ready,
        weight.short(),
        requireNotNull(next).short(),
        range.max,
        sets,
    )

    standing == ProgressionReadiness.Standing.PARTIAL ->
        pluralStringResource(R.plurals.session_progression_partial, sets, topped, sets, range.max)

    standing == ProgressionReadiness.Standing.UNDER ->
        stringResource(R.string.session_progression_under, range.min)

    // Topped but with nothing to suggest — a bodyweight movement, say.
    else -> stringResource(R.string.session_progression_topped, range.max)
}

private const val PIP = 10
private const val HOLLOW_STROKE = 1.5
private const val MAX_PIPS = 6

/**
 * The escape hatch, and only when there is something to escape.
 *
 * A `TextButton` rather than a tinted `Text`: it brings the affordance, the
 * ripple, the 48 dp target and the button role for free. Hand-rolled, it was a
 * bare line in the same colour as the sentence above it, distinguished only by
 * two points of font weight — which is to say, not discoverable at all.
 *
 * No confirmation dialog. One would cost the busy-gym case the very thing this
 * banner exists to save.
 */
@Composable
private fun KeepWeight(weight: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.testTag("session:keepWeight")) {
        Text(stringResource(R.string.session_keep_weight, weight))
    }
}
