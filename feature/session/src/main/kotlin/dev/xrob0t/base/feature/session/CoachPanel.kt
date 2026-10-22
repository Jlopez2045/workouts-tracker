package dev.xrob0t.base.feature.session

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.ToneDot
import dev.xrob0t.base.core.designsystem.component.asFineChange
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.Reading
import dev.xrob0t.base.core.model.Verdict
import kotlinx.coroutines.delay

/**
 * What the log says about this exercise, at the one moment it can still change
 * the set: before the weight is loaded.
 *
 * The most pressing cue on its own, the rest one tap away — a card that lists
 * five findings mid-workout gets none of them read. Then what to aim for, then
 * where the series stands, in that order of use.
 */
@Composable
internal fun CoachPanel(coaching: Coaching, stepId: Long, actions: SessionActions, modifier: Modifier = Modifier) {
    if (coaching.cues.isEmpty() && coaching.aim == null && coaching.status == null) return
    // Per set: the card is not recreated between sets, and an open list would carry over.
    var expanded by rememberSaveable(stepId) { mutableStateOf(false) }
    val shown = if (expanded) coaching.cues else coaching.cues.take(1)

    Column(modifier.fillMaxWidth().testTag("session:coach"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (shown.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.forEach { CueRow(it, actions) }
                if (coaching.cues.size > 1) MoreToggle(coaching.cues.size - 1, expanded) { expanded = !expanded }
            }
        }
        coaching.aim?.let { Line(it.text()) }
        coaching.status?.let { Line(it.text()) }
    }
}

@Composable
private fun CueRow(cue: Cue, actions: SessionActions) {
    ToneLine(cue.tone, cue.text()) { CueAction(cue, actions) }
}

/** A dot in the finding's tone, the sentence, and the one tap it offers, if any. */
@Composable
private fun ToneLine(
    tone: Pattern.Tone,
    text: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToneDot(tone)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}

/** The action a cue names, where it is one tap: a load into the field, or calibration on. */
@Composable
private fun CueAction(cue: Cue, actions: SessionActions) {
    val load = when (cue) {
        is Cue.TooHard -> cue.lighter
        is Cue.TooEasy -> cue.heavier
        is Cue.Reset -> cue.to
        else -> null
    }
    when {
        load != null -> TextButton(
            onClick = { actions.onDraft { it.copy(weight = load) } },
            modifier = Modifier.testTag("session:coach:use"),
        ) { Text(stringResource(R.string.coach_use_load, load.short())) }

        cue is Cue.Calibrate -> TextButton(
            onClick = { actions.onDraft(SetDraft::toggleCalibration) },
            modifier = Modifier.testTag("session:coach:calibrate"),
        ) { Text(stringResource(R.string.coach_calibrate_action)) }
    }
}

@Composable
private fun MoreToggle(more: Int, expanded: Boolean, onToggle: () -> Unit) {
    TextButton(onClick = onToggle, modifier = Modifier.testTag("session:coach:more")) {
        Text(
            if (expanded) {
                stringResource(R.string.coach_fewer)
            } else {
                pluralStringResource(R.plurals.coach_more, more, more)
            },
        )
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Cue.text(): String = when (this) {
    is Cue.TooHard -> stringResource(R.string.coach_too_hard, byReps.short())

    is Cue.TooEasy -> stringResource(R.string.coach_too_easy, byReps.short())

    is Cue.LoneDecline -> stringResource(R.string.coach_lone_decline, change.asFineChange())

    is Cue.TooGood -> stringResource(R.string.coach_too_good, change.asFineChange())

    is Cue.Reset -> pluralStringResource(R.plurals.coach_reset, sessions, sessions, load.short())

    is Cue.Hold -> pluralStringResource(R.plurals.coach_hold, sessions, sessions, load.short())

    is Cue.SmallerStep ->
        pluralStringResource(R.plurals.coach_smaller_step, firstSetReps, load.short(), firstSetReps, rangeMin)

    Cue.Calibrate -> stringResource(R.string.coach_calibrate)
}

@Composable
private fun Aim.text(): String = when (this) {
    is Aim.Beat -> stringResource(R.string.coach_beat, load.short(), reps.joinToString(" · "))
    is Aim.NewLoad -> stringResource(R.string.coach_new_load, load.short(), rangeMin)
}

@Composable
private fun SeriesStatus.text(): String = when (this) {
    is SeriesStatus.Settling -> stringResource(R.string.coach_settling, session, Reading.SETTLING_SESSIONS)

    SeriesStatus.Revised -> stringResource(R.string.coach_revised)

    SeriesStatus.NewSlot -> stringResource(R.string.coach_new_slot)

    is SeriesStatus.ToVerdict -> pluralStringResource(R.plurals.coach_to_verdict, sessions, sessions)

    is SeriesStatus.Judged -> stringResource(
        R.string.coach_judged,
        stringResource(comparison.verdict.labelRes()),
        comparison.change.asFineChange(),
        (comparison.threshold * PERCENT).short(),
    )
}

private fun Verdict.labelRes(): Int = when (this) {
    Verdict.UP -> R.string.coach_verdict_up
    Verdict.FLAT -> R.string.coach_verdict_flat
    Verdict.DOWN -> R.string.coach_verdict_down
    Verdict.TOO_EARLY -> R.string.coach_verdict_too_early
}

/**
 * The rest guard: the rest before this set is still short of the plan.
 *
 * Rest is one of the conditions that make two sessions comparable, and the one
 * most often cut when the gym is busy — a set started a minute early reads as
 * lost strength. Ticks while it applies and disappears once the plan is near
 * enough, so it never nags a set that is ready.
 */
@Composable
internal fun RestGuard(startedAtUtcMillis: Long?, plannedSeconds: Int?, modifier: Modifier = Modifier) {
    if (startedAtUtcMillis == null || plannedSeconds == null || plannedSeconds <= 0) return
    var elapsed by remember(startedAtUtcMillis) { mutableIntStateOf(startedAtUtcMillis.elapsedSeconds()) }
    val enough = (plannedSeconds * REST_ENOUGH).toInt()

    // delay() is cancellable on its own; the loop ends with the guard.
    LaunchedEffect(startedAtUtcMillis, enough) {
        while (elapsed < enough) {
            delay(TICK_MILLIS)
            elapsed = startedAtUtcMillis.elapsedSeconds()
        }
    }
    if (elapsed >= enough) return

    ToneLine(
        tone = Pattern.Tone.WATCH,
        text = stringResource(
            R.string.coach_rest_short,
            elapsed.formatClock(),
            plannedSeconds.formatClock(),
            (plannedSeconds - elapsed).formatClock(),
        ),
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("session:restGuard"),
    )
}

/**
 * What the exercise just finished asks of the next session — the plan the next
 * workout opens with, said while the sets are fresh.
 */
@Composable
internal fun ProgressionReadiness.nextTime(): String? = when {
    isReady -> stringResource(R.string.coach_next_add, requireNotNull(next).short(), range.min)

    standing == ProgressionReadiness.Standing.PARTIAL ->
        stringResource(R.string.coach_next_hold, weight.short(), range.max)

    standing == ProgressionReadiness.Standing.UNDER ->
        stringResource(R.string.coach_next_hold, weight.short(), range.min)

    else -> null
}

private const val PERCENT = 100.0

/** Within a tenth of the planned rest is rested: nobody times a rest to the second. */
private const val REST_ENOUGH = 0.9
