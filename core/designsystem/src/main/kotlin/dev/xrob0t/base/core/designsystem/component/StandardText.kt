package dev.xrob0t.base.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.designsystem.R
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.MachineSetup
import dev.xrob0t.base.core.model.SetupSlot
import dev.xrob0t.base.core.model.Tempo
import dev.xrob0t.base.core.model.TempoPhase

/**
 * The standard in words, one line per part: "Seat 4 · Handle 2" over "Lower 3s · pause 1s · lift 1s · pause 0s".
 * Also the accessibility label, so a screen reader names settings instead of reading punctuation.
 */
@Composable
fun ExerciseStandard.spelledOut(): String = listOfNotNull(
    setup.takeUnless(MachineSetup::isEmpty)?.spelledOut(),
    tempo?.spelledOut(),
).joinToString("\n")

@Composable
private fun MachineSetup.spelledOut(): String = SetupSlot.entries
    .mapNotNull { slot -> this[slot]?.let { "${stringResource(slot.labelRes())}$NO_BREAK_SPACE${it.text}" } }
    .joinToString(SEPARATOR)

/** Every phase, zeros included: the words exist to make the order of the four digits unmistakable. */
@Composable
private fun Tempo.spelledOut(): String = listOf(
    stringResource(R.string.tempo_phase_lower, lowering.text()),
    stringResource(R.string.tempo_phase_pause, pauseAfterLowering.text()),
    stringResource(R.string.tempo_phase_lift, lift.text()),
    stringResource(R.string.tempo_phase_pause, pauseAfterLifting.text()),
).joinToString(SEPARATOR)

@Composable
private fun TempoPhase.text(): String = when (this) {
    is TempoPhase.Seconds -> stringResource(R.string.tempo_seconds, value)
    TempoPhase.Explosive -> stringResource(R.string.tempo_explosive)
}

/** Exhaustive, so a new [SetupSlot] fails to compile until it has a word. */
@StringRes
private fun SetupSlot.labelRes(): Int = when (this) {
    SetupSlot.SEAT -> R.string.setup_slot_seat
    SetupSlot.PAD -> R.string.setup_slot_pad
    SetupSlot.HANDLE -> R.string.setup_slot_handle
    SetupSlot.RANGE -> R.string.setup_slot_range
    SetupSlot.FOOT -> R.string.setup_slot_foot
}

private const val SEPARATOR = " · "

/** Keeps "Seat 4" and "pause 0s" whole, so a narrow tooltip wraps only between parts. */
private const val NO_BREAK_SPACE = '\u00A0'
