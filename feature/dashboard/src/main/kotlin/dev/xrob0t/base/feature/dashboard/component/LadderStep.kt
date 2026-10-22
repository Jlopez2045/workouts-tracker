package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/** One session on the [LadderChart]: the reps of each set, in order, and the load they were done at. */
@Immutable
data class LadderStep(val date: LocalDate, val reps: List<Int>, val load: Double?)
