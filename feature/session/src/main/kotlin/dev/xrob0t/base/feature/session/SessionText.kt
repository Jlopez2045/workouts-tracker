package dev.xrob0t.base.feature.session

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.SessionStep

/** `150` → `"2:30"`. */
internal fun Int.formatClock(): String = "%d:%02d".format(this / SECONDS_PER_MINUTE, this % SECONDS_PER_MINUTE)

/** What the plan asked for, under the exercise name. */
@Composable
internal fun SessionStep.Work.targetLabel(): String {
    val effort = when (val target = effort) {
        is EffortTarget.Exactly -> "${target.reps}"
        is EffortTarget.Range -> "${target.min}–${target.max}"
        EffortTarget.AsManyAsPossible -> stringResource(R.string.session_amrap)
        is EffortTarget.Timed -> "${target.seconds}s"
        is EffortTarget.Distance -> "${target.metres}m"
        is EffortTarget.Calories -> "${target.kcal} kcal"
    }
    val load = when (val target = load) {
        is LoadTarget.Absolute -> " @ ${target.weight.kilograms.trim()} kg"

        is LoadTarget.PercentOfOneRepMax -> " @ ${target.percent}% 1RM"

        // Both halves: the fraction says why, the kilos say what to load.
        is LoadTarget.PercentOfWorkingWeight ->
            target.resolved
                ?.let { " @ ${target.percent}% · ${it.kilograms.trim()} kg" }
                ?: " @ ${target.percent}% working"

        is LoadTarget.Rir -> " @ ${target.value.trim()} RIR"

        is LoadTarget.BodyweightPlus ->
            if (target.added.value == 0L) "" else " @ BW + ${target.added.kilograms.trim()} kg"

        LoadTarget.Unspecified -> ""
    }
    return stringResource(R.string.session_target, effort + load)
}

/** One line in the list below the card. */
internal fun SessionStep.rowLabel(name: String): String = when (this) {
    is SessionStep.Work -> if (round > 1) "$name  ×$round" else name
    is SessionStep.Rest -> "rest ${planned.inWholeSeconds.toInt().formatClock()}"
}

/** What actually happened, right-aligned so the column reads as a log. */
internal fun SessionStep.resultLabel(): String = when (this) {
    is SessionStep.Work -> workResultLabel()
    is SessionStep.Rest -> actualSeconds?.formatClock() ?: unsettledLabel(isSkipped)
}

private fun SessionStep.Work.workResultLabel(): String {
    val done = result ?: return unsettledLabel(isSkipped)

    return buildString {
        done.reps?.let { append(it) }
        done.seconds?.let { if (isEmpty()) append("${it}s") }
        done.weight?.let { append(" × ${it.kilograms.trim()} kg") }
        done.rir?.let { append("  ${it.trim()} RIR") }
    }.trim()
}

private fun unsettledLabel(isSkipped: Boolean): String = if (isSkipped) SKIPPED else ""

private fun Double.trim(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private const val SECONDS_PER_MINUTE = 60

/** An em dash reads as "deliberately not done", where a blank reads as "not yet". */
private const val SKIPPED = "—"
