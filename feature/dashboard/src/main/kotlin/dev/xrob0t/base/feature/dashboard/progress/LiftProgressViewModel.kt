package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.Breadth
import dev.xrob0t.base.core.model.CalibrationSummary
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.core.model.SeriesScope
import dev.xrob0t.base.core.model.Slot
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.active
import dev.xrob0t.base.core.model.patternsOf
import dev.xrob0t.base.core.model.series
import dev.xrob0t.base.feature.dashboard.LiftProgressRoute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class LiftProgressUiState(
    val name: String = "",
    /** One line pooling every slot and card — see [SeriesScope.EXERCISE]. */
    val exerciseOnly: Boolean = false,
    /** The exercise's series still in the programme, most recently trained first. */
    val active: List<SeriesPanel> = emptyList(),
    /** Its series that ended — a slot moved, a card revised, or the lift dropped. Newest first. */
    val earlier: List<SeriesPanel> = emptyList(),
    /** Changed too often to judge: said once, above every series, because it is about all of them. */
    val churn: Pattern.Churn? = null,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && active.isEmpty() && earlier.isEmpty()
}

/** One series and what the log says about it. */
@Immutable
data class SeriesPanel(val series: Series, val patterns: List<Pattern> = emptyList())

/**
 * One exercise, series by series.
 *
 * An exercise is not one line here unless asked for. The same lift in two slots,
 * or before and after its card was revised, is two measurements (Part XVIII §B.1),
 * and drawing them as one line can draw the change of slot as progress or regression.
 */
@HiltViewModel
class LiftProgressViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val savedState: SavedStateHandle,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val route = savedState.toRoute<LiftProgressRoute>()
    private val id = ExerciseId(route.exerciseId)

    // Starts as the board was drawn; a flip here is this screen's own.
    private val exerciseOnly = savedState.getStateFlow(KEY_EXERCISE_ONLY, route.exerciseOnly)

    val uiState: StateFlow<LiftProgressUiState> = combine(history.observeHistory(), exerciseOnly, ::stateOf)
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LiftProgressUiState())

    fun onExerciseOnlyChange(value: Boolean) {
        savedState[KEY_EXERCISE_ONLY] = value
    }

    private fun stateOf(result: DataResult<TrainingHistory>, exerciseOnly: Boolean): LiftProgressUiState =
        when (result) {
            is DataResult.Failure -> LiftProgressUiState(isLoading = false, error = result.error)
            is DataResult.Success -> result.data.liftProgress(id, clock.millis(), zone, exerciseOnly)
        }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val KEY_EXERCISE_ONLY = "exerciseOnly"
    }
}

/**
 * One exercise's series at [nowUtcMillis], split into those still trained and those
 * that ended — or, [exerciseOnly], one line pooling them all.
 *
 * Findings are always judged per slot, as [ProgressViewModel] explains; the one
 * pooled line carries every slot's.
 */
internal fun TrainingHistory.liftProgress(
    id: ExerciseId,
    nowUtcMillis: Long,
    zone: ZoneId,
    exerciseOnly: Boolean = false,
): LiftProgressUiState {
    val all = series(zone)
    val mine = all.of(id)
    // Against the whole programme's breadth: a lone decline is lone only next to everything else.
    val breadth = Breadth.of(all.active(nowUtcMillis))
    val patterns = patternsOf(mine.active(nowUtcMillis), mine, breadth, CalibrationSummary(emptyList()))
    val findings = patterns.filter { it.series != null }
    val lines = if (exerciseOnly) series(zone, SeriesScope.EXERCISE).of(id) else mine
    val currentKeys = lines.active(nowUtcMillis).map { it.key }.toSet()
    val (active, earlier) = lines.partition { it.key in currentKeys }

    return LiftProgressUiState(
        name = mine.firstOrNull()?.exercise?.name ?: namesById()[id].orEmpty(),
        exerciseOnly = exerciseOnly,
        active = active.map { line ->
            SeriesPanel(line, findings.filter { exerciseOnly || it.series?.key == line.key })
        },
        earlier = earlier.map(::SeriesPanel),
        churn = patterns.filterIsInstance<Pattern.Churn>().firstOrNull(),
        isLoading = false,
    )
}

/** [id]'s series, most recently trained first. */
private fun List<Series>.of(id: ExerciseId): List<Series> =
    filter { it.exercise.id == id }.sortedByDescending { it.latest.atUtcMillis }

/** What tells one exercise's series apart: where it sat, and since when. */
private val Series.key: Pair<Slot?, Long?> get() = slot to openedAtUtcMillis
