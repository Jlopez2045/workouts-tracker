package dev.xrob0t.base.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.ValueChip
import dev.xrob0t.base.core.designsystem.component.spelledOut
import dev.xrob0t.base.core.designsystem.theme.NumberStyle
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SetPosition
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * The set you are about to do.
 *
 * Values, not editors: the numbers are already right most of the time, so they
 * are shown large and flanked by steppers rather than sitting in text fields.
 * Nothing here opens the keyboard — that is the difference between two seconds
 * and twenty.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkCard(uiState: SessionUiState, step: SessionStep.Work, actions: SessionActions) {
    val draft = uiState.draft ?: return
    val coaching = uiState.coaching()

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        WorkHeader(uiState, step, actions)

        // Before the numbers: what to do differently is decided before the weight is loaded,
        // and a set already logged has nothing left to change.
        if (step.result == null) {
            // Rest makes working sets comparable; a warm-up's rest decides nothing.
            if (step.type == WorkSetType.WORKING) RestGuard(uiState.restStartedAtUtcMillis, uiState.plannedRestBefore)
            CoachPanel(coaching, step.id.value, actions, Modifier.padding(bottom = 8.dp))
        }

        SetInputs(step, draft, uiState.previous, uiState.weightStepFor(step.exerciseId), actions)

        // Under the numbers, above the buttons: it explains the weight already
        // sitting in the field, so it has to be read after that field and before
        // the tap that commits it.
        if (step.result == null && coaching.showsBanner) {
            ProgressionBanner(uiState.progression, uiState.keptPreviousWeight, actions.onKeepPreviousWeight)
        }

        // Skip left, log right: the primary action sits under the thumb on the
        // side it is reached from, and the destructive-ish one is furthest from
        // it — so a mis-tap costs a skipped set far less often.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = actions.onSkip, modifier = Modifier.testTag("session:skip")) {
                Text(stringResource(R.string.session_skip))
            }
            // "Update" when the step already carries a result: the same control
            // does both jobs, so revisiting a logged set needs no second panel.
            LogButton(
                onClick = actions.onLog,
                modifier = Modifier.weight(1f),
                labelRes = if (step.result == null) R.string.session_log else R.string.session_update,
            )
        }
    }
}

@Composable
private fun WorkHeader(uiState: SessionUiState, step: SessionStep.Work, actions: SessionActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Eyebrow(step.eyebrow(uiState.setPosition(step)))
            Text(
                text = uiState.nameOf(step.exerciseId).ifBlank { stringResource(R.string.session_unknown) },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Swapping is first class, not an escape hatch: a busy machine is the
        // most common reason a session departs from its plan, and the departure
        // is worth recording rather than hiding.
        TextButton(onClick = { actions.onOpenSwap(true) }, modifier = Modifier.testTag("session:swap")) {
            Text(stringResource(R.string.session_swap))
        }
    }

    Text(
        text = step.targetLabel(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )

    StandardLine(uiState.standardFor(step.exerciseId))
}

/**
 * The exercise's standard under its name. Press and hold spells it out: the notation is right to read at
 * a glance but not something to have to remember, and the editor's legend is not on this screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StandardLine(standard: ExerciseStandard) {
    if (standard.isEmpty) return

    val spelled = standard.spelledOut()
    val scope = rememberCoroutineScope()
    val tooltip = rememberTooltipState(isPersistent = true)

    // Driven here, not by TooltipBox's own long press, which hides the tooltip the moment the finger
    // lifts — exactly when reading starts.
    LaunchedEffect(tooltip.isVisible) {
        if (tooltip.isVisible) {
            delay(STANDARD_TOOLTIP_MILLIS)
            tooltip.dismiss()
        }
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(spelled) } },
        state = tooltip,
        modifier = Modifier.padding(bottom = 8.dp),
        // Not focusable, so a visible tooltip never swallows the tap meant for Log set.
        focusable = false,
        enableUserInput = false,
    ) {
        Text(
            text = standard.notation(),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                // No click to perform, so no clickable ripple promising one.
                .pointerInput(Unit) { detectTapGestures(onLongPress = { scope.launch { tooltip.show() } }) }
                .semantics { contentDescription = spelled }
                .testTag("session:standard"),
        )
    }
}

/**
 * The three numbers, each with what it was last time to its left.
 *
 * Effort first, then load, then RIR — the order they are decided in, and the
 * order they are read out loud.
 */
@Composable
private fun SetInputs(
    step: SessionStep.Work,
    draft: SetDraft,
    previous: SetResult?,
    weightStep: Long,
    actions: SessionActions,
) {
    if (step.effort is EffortTarget.Timed) {
        Stepper(
            labelRes = R.string.session_seconds,
            value = draft.seconds ?: 0,
            unit = "s",
            ghost = previous?.seconds?.let { "${it}s" },
            onDown = { actions.onDraft { d -> d.plusSeconds(-SECONDS_STEP) } },
            onUp = { actions.onDraft { d -> d.plusSeconds(SECONDS_STEP) } },
            onType = { typed -> actions.onDraft { d -> d.withSeconds(typed.toInt()) } },
        )
    } else {
        Stepper(
            labelRes = R.string.session_reps,
            value = draft.reps ?: 0,
            unit = "",
            ghost = previous?.repsAtStop?.toString(),
            onDown = { actions.onDraft { d -> d.plusReps(-1) } },
            onUp = { actions.onDraft { d -> d.plusReps(1) } },
            onType = { typed -> actions.onDraft { d -> d.withReps(typed.toInt()) } },
        )
    }

    Stepper(
        labelRes = R.string.session_weight,
        value = ((draft.weight?.value ?: 0L) / GRAMS_PER_KG).toInt(),
        unit = "kg",
        ghost = previous?.weight?.takeIf { it.value > 0 }?.kilograms?.trimZero(),
        decimals = draft.weight?.kilograms,
        onDown = { actions.onDraft { d -> d.plusGrams(-weightStep) } },
        onUp = { actions.onDraft { d -> d.plusGrams(weightStep) } },
        onType = { typed -> actions.onDraft { d -> d.withKilograms(typed) } },
    )

    RirRow(draft.rir, previous?.rir) { value -> actions.onDraft { it.copy(rir = value) } }

    // Working sets counted in reps: a warm-up is light on purpose, and a hold or a distance has no reps to guess.
    if (step.isCalibratable) CalibrationInput(draft, actions)
}

/**
 * The occasional set taken past its stop to real failure, to check the RIR the
 * log runs on (Part XVIII §D.5).
 *
 * One quiet chip rather than a field on every set: the book asks for this now and
 * then, not weekly, and a control that is always open gets used by accident.
 */
@Composable
private fun CalibrationInput(draft: SetDraft, actions: SessionActions) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
            selected = draft.isCalibrating,
            onClick = { actions.onDraft(SetDraft::toggleCalibration) },
            label = { Text(stringResource(R.string.session_calibrate)) },
            modifier = Modifier.testTag("session:calibrate"),
        )
        if (draft.isCalibrating) {
            Text(
                text = stringResource(R.string.session_calibrate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Stepper(
                labelRes = R.string.session_failure_reps,
                value = draft.failureReps ?: 0,
                unit = "",
                onDown = { actions.onDraft { d -> d.plusFailureReps(-1) } },
                onUp = { actions.onDraft { d -> d.plusFailureReps(1) } },
                onType = { typed -> actions.onDraft { d -> d.withFailureReps(typed.toInt()) } },
            )
        }
    }
}

/**
 * Asked once per set, optional, and never blocking.
 *
 * RIR is what future progression needs, but demanding it on every set is
 * friction paid on every rep — so tapping the selected chip clears it again.
 */
@Composable
private fun RirRow(current: Double?, ghost: Double?, onRir: (Double?) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.session_rir),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        // Same ghost column and same right edge as the steppers above, so the
        // three rows read as one aligned control block rather than two shapes.
        Ghost(ghost?.trimZero())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RIR_OPTIONS.forEach { value ->
                ValueChip(
                    text = value.toInt().toString(),
                    onClick = { onRir(if (current == value) null else value) },
                    selected = current == value,
                )
            }
        }
    }
}

/**
 * A rest, counting up.
 *
 * Counting **up** rather than down on purpose: the plan is a target, not a rule,
 * and a timer that hits zero and stops implies you were late. The planned figure
 * sits beside it so overshooting is visible without being scolded.
 *
 * The alarm at the plan is not rung from here: this card is not on screen when
 * the phone is locked, which is when the alarm matters most. `RestAlarmSync`
 * schedules it with the system; this card only offers to stop it.
 */
@Composable
internal fun RestCard(
    step: SessionStep.Rest,
    startedAtUtcMillis: Long?,
    isAlarmRinging: Boolean,
    actions: SessionActions,
) {
    val planned = step.planned.inWholeSeconds.toInt()

    // Measured from when the previous set was logged, not from when this card
    // appeared: the clock is a fact about the workout, so revisiting a row, or
    // leaving the app, cannot restart it. No start time means the set before it
    // has not been finished, and a rest that has not begun does not count.
    var elapsed by remember(step.id, startedAtUtcMillis) {
        mutableIntStateOf(startedAtUtcMillis.elapsedSeconds())
    }

    LaunchedEffect(step.id, startedAtUtcMillis) {
        if (startedAtUtcMillis == null) return@LaunchedEffect

        while (coroutineContext.isActive) {
            delay(TICK_MILLIS)
            elapsed = startedAtUtcMillis.elapsedSeconds()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Eyebrow(stringResource(R.string.session_rest))
        Text(
            text = if (startedAtUtcMillis == null) NOT_STARTED else elapsed.formatClock(),
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize),
            color =
            if (elapsed >= planned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("session:restClock"),
        )
        Text(
            text = stringResource(R.string.session_rest_planned, planned.formatClock()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (isAlarmRinging) StopAlarmButton(actions.onSilenceAlarm)
        RestActions(elapsed, actions)
    }
}

/**
 * Silences the alarm and leaves the rest running.
 *
 * Its own button rather than a side effect of Log rest: the alarm says the plan
 * is up, not that you are ready, and a few more seconds before the next set
 * should not cost a ringing phone.
 */
@Composable
private fun StopAlarmButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        // The log button's shape and height: as big a target, for the same chalked hands.
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp).testTag("session:stopAlarm"),
    ) {
        Text(stringResource(R.string.session_stop_alarm))
    }
}

/**
 * Skip left, log right — the same order as the set card, so the thumb learns one
 * layout for the whole workout.
 *
 * Skipping a rest is not the same as logging a zero-second one: it says the rest
 * did not happen, where a logged zero would claim you took none and count toward
 * how long the session ran.
 */
@Composable
private fun RestActions(elapsed: Int, actions: SessionActions) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = actions.onSkip, modifier = Modifier.testTag("session:skipRest")) {
            Text(stringResource(R.string.session_skip))
        }
        LogButton(
            onClick = { actions.onRestDone(elapsed) },
            modifier = Modifier.weight(1f),
            labelRes = R.string.session_log_rest,
        )
    }
}

@Composable
private fun Stepper(
    labelRes: Int,
    value: Int,
    unit: String,
    onDown: () -> Unit,
    onUp: () -> Unit,
    onType: (Double) -> Unit,
    ghost: String? = null,
    decimals: Double? = null,
) {
    var typing by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Ghost(ghost)
        StepperButton(Icons.Default.KeyboardArrowDown, R.string.session_decrease, onDown)
        Text(
            text = decimals?.trimZero() ?: value.toString(),
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
            textAlign = TextAlign.Center,
            maxLines = 1,
            // A *minimum* width, not a fixed one: it holds the column steady
            // for ordinary values so 9 → 10 does not nudge the up-chevron under
            // the thumb, but a fixed width clipped "32.5" to "32." at larger
            // font scales — and truncating the number is far worse than a
            // little movement.
            // Tappable, because the arrows serve the common adjustment and the
            // keypad has to cover everything else — an unreachable number would
            // make the increment a cage.
            modifier = Modifier
                .widthIn(min = VALUE_WIDTH.dp)
                .clickable { typing = true }
                .testTag("session:value"),
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = UNIT_WIDTH.dp),
        )
        StepperButton(Icons.Default.KeyboardArrowUp, R.string.session_increase, onUp)
    }

    if (typing) {
        NumberEntryDialog(
            labelRes = labelRes,
            initial = decimals?.trimZero() ?: value.toString(),
            onDismiss = { typing = false },
            onConfirm = {
                onType(it)
                typing = false
            },
        )
    }
}

/**
 * What this was last done at, sitting immediately left of the control that
 * changes it.
 *
 * Ghosted rather than stated: it is a reference point, not a value in play, and
 * at full weight it would compete with the number about to be logged. The slot
 * keeps its width when there is no history, so the live numbers never shift
 * sideways between one set and the next — a control that moves under the thumb
 * is worse than a blank.
 */
@Composable
private fun Ghost(text: String?, modifier: Modifier = Modifier) {
    Text(
        text = text.orEmpty(),
        style = NumberStyleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = GHOST_ALPHA),
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = modifier.widthIn(min = GHOST_WIDTH.dp).padding(end = 8.dp).testTag("session:ghost"),
    )
}

/**
 * "Set 2 of 3", or the kind of set when it is not a working one.
 *
 * Counts sets of this exercise rather than rounds of a block. Sets are written
 * out individually now, so "round 2" no longer names anything — and where you
 * are in *this exercise* was the more useful sentence anyway, since it is what
 * tells you how much is left of the thing you are actually doing.
 */
@Composable
private fun SessionStep.Work.eyebrow(position: SetPosition?): String = when {
    type != WorkSetType.WORKING -> type.name.lowercase()

    position != null && position.total > 1 ->
        stringResource(R.string.session_set_of, position.index + 1, position.total)

    else -> stringResource(R.string.session_set)
}

private fun Double.trimZero(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private val RIR_OPTIONS = listOf(0.0, 1.0, 2.0, 3.0, 4.0)
private const val SECONDS_STEP = 5
private const val GRAMS_PER_KG = 1_000L
internal const val TICK_MILLIS = 1_000L

/** Long enough to read both lines, short enough not to sit in the way. */
private const val STANDARD_TOOLTIP_MILLIS = 4_000L

/** Legible as a reference, quiet enough not to be mistaken for the live value. */
private const val GHOST_ALPHA = 0.45f

/** Shown when the preceding set has not been logged, so the rest has not begun. */
private const val NOT_STARTED = "–:--"

/** Seconds since an epoch stamp, floored at zero against a clock that moved back. */
internal fun Long?.elapsedSeconds(): Int =
    this?.let { ((System.currentTimeMillis() - it) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0) } ?: 0

/** Fixed so the three reference values align and the controls never shift. */
private const val GHOST_WIDTH = 52

/** Holds three digits at the default font scale; grows rather than clipping. */
private const val VALUE_WIDTH = 58
private const val UNIT_WIDTH = 22

/**
 * The header of a finished workout.
 *
 * Replaces the logging card entirely rather than disabling it: a completed
 * session is a record, and a greyed-out "Log set" button would invite a tap
 * that can never do anything.
 */
@Composable
internal fun FinishedSummary(session: WorkoutSession) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Eyebrow(stringResource(R.string.session_completed))
        Text(
            text = pluralStringResource(
                R.plurals.history_summary,
                session.completedSets,
                session.durationLabel(),
                session.completedSets,
                (session.adherence * PERCENT).roundToInt(),
            ),
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Wall-clock length of the workout, which is not the sum of its steps. */
private fun WorkoutSession.durationLabel(): String {
    val finished = finishedAtUtcMillis ?: return ""
    return ((finished - startedAtUtcMillis) / MILLIS_PER_SECOND).toInt().formatClock()
}

private const val PERCENT = 100
private const val MILLIS_PER_SECOND = 1_000L
