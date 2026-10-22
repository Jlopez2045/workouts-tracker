package dev.xrob0t.base.feature.exercises.edit

import androidx.annotation.StringRes
import dev.xrob0t.base.feature.exercises.R

/**
 * A worked example under an input: the line as typed, and the real machine it describes. Notation stays
 * in code because it is not translated; `StandardExamplesTest` parses every one.
 */
internal data class StandardExample(val notation: String, @StringRes val descriptionRes: Int)

/** One per slot, in slot order. */
internal val SETUP_EXAMPLES = listOf(
    StandardExample("S:4", R.string.example_setup_seat),
    StandardExample("P:2", R.string.example_setup_pad),
    StandardExample("H:3", R.string.example_setup_handle),
    StandardExample("R:5", R.string.example_setup_range),
    StandardExample("F:2", R.string.example_setup_foot),
)

/** A controlled tempo, a pause with an explosive lift, and a hold at the top. */
internal val TEMPO_EXAMPLES = listOf(
    StandardExample("3-1-1-0", R.string.example_tempo_controlled),
    StandardExample("2-1-X-0", R.string.example_tempo_paused),
    StandardExample("4-0-1-2", R.string.example_tempo_squeeze),
)
