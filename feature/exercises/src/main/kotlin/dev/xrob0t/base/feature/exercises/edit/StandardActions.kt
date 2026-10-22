package dev.xrob0t.base.feature.exercises.edit

/** Grouped like `BlockActions`: three loose `(String) -> Unit`s would compile just as happily in the wrong order. */
internal data class StandardActions(
    val onSetupChange: (String) -> Unit,
    val onTempoChange: (String) -> Unit,
    val onReasonChange: (String) -> Unit,
)
