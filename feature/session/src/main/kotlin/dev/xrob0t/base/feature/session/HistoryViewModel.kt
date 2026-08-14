package dev.xrob0t.base.feature.session

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.WorkoutSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/**
 * A month of training, with its sessions.
 *
 * Grouping happens here rather than in the list so the month bar and the
 * separators are driven by one calculation — two independent groupings of the
 * same data is how a header ends up disagreeing with the rows under it.
 */
@Immutable
data class HistoryMonth(val month: YearMonth, val sessions: List<WorkoutSession>)

@Immutable
data class HistoryUiState(
    val months: List<HistoryMonth> = emptyList(),
    val isLoading: Boolean = true,
    /** Null until the user has picked one; the newest month is shown by default. */
    val selected: YearMonth? = null,
    val pendingDelete: SessionId? = null,
) {
    val isEmpty: Boolean get() = !isLoading && months.isEmpty()

    /** Falls back to the newest month so the screen always opens on real data. */
    val current: HistoryMonth? get() = months.firstOrNull { it.month == selected } ?: months.firstOrNull()
}

@HiltViewModel
class HistoryViewModel @Inject constructor(private val sessions: SessionRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessions.observeHistory().collect { result ->
                if (result is DataResult.Success) {
                    _uiState.update { it.copy(months = result.data.byMonth(), isLoading = false) }
                }
            }
        }
    }

    fun onSelectMonth(month: YearMonth) = _uiState.update { it.copy(selected = month) }

    fun onAskDelete(id: SessionId?) = _uiState.update { it.copy(pendingDelete = id) }

    /** The only delete in the app besides discarding a live session. */
    fun onConfirmDelete() {
        val id = _uiState.value.pendingDelete ?: return
        viewModelScope.launch {
            sessions.discard(id)
            _uiState.update { it.copy(pendingDelete = null) }
        }
    }
}

/** Newest month first, and newest session first within it. */
private fun List<WorkoutSession>.byMonth(): List<HistoryMonth> = groupBy { it.startedAtUtcMillis.toMonth() }
    .toSortedMap(compareByDescending { it })
    .map { (month, sessions) -> HistoryMonth(month, sessions.sortedByDescending(WorkoutSession::startedAtUtcMillis)) }

/** Stored UTC, grouped local — a workout belongs to the month you trained in. */
private fun Long.toMonth(): YearMonth = YearMonth.from(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))
