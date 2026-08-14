package dev.xrob0t.base.feature.exercises

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.exercises.list.ExercisesUiState
import dev.xrob0t.base.feature.exercises.list.ExercisesViewModel
import dev.xrob0t.base.feature.exercises.list.archivedToggle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class) // advanceUntilIdle
class ExercisesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeExerciseRepository()

    private val bench =
        ExerciseTree(
            root = exercise(1, "Barbell Bench Press"),
            variants = listOf(exercise(2, "Incline Barbell Bench", parent = 1)),
        )
    private val squat = ExerciseTree(root = exercise(3, "Back Squat"), variants = emptyList())

    @Test
    fun `starts loading then reports an empty catalogue`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.uiState.test {
            assertEquals(ExercisesUiState.Loading, awaitItem())
            assertEquals(ExercisesUiState.Empty(showArchived = false), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Regression: archiving the last exercise leaves an empty list. An earlier
     * version rendered the reveal-archived toggle only for `Content`, so the
     * toggle vanished exactly when it was needed — and with no delete, that
     * exercise became unreachable.
     */
    @Test
    fun `the archived toggle stays available when the list empties`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.uiState.test {
            repository.emit(listOf(bench))
            awaitContent()

            repository.emit(emptyList()) // as if the only exercise was archived

            val empty = awaitUntil<ExercisesUiState.Empty>()
            assertNotNull("the toggle must remain reachable", empty.archivedToggle())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `no toggle while loading or after a failure`() {
        assertNull(ExercisesUiState.Loading.archivedToggle())
        assertNull(ExercisesUiState.Error(DataError.Conflict).archivedToggle())
    }

    @Test
    fun `emits content once exercises exist`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.uiState.test {
            repository.emit(listOf(bench, squat))

            val state = awaitContent()
            assertEquals(listOf("Barbell Bench Press", "Back Squat"), state.trees.map { it.root.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `search matches a root by name`() = runTest {
        val viewModel = ExercisesViewModel(repository)
        repository.emit(listOf(bench, squat))

        viewModel.uiState.test {
            viewModel.onQueryChange("squat")

            val state = awaitContent { it.query == "squat" }
            assertEquals(listOf("Back Squat"), state.trees.map { it.root.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `search matching only a variant keeps its parent visible`() = runTest {
        val viewModel = ExercisesViewModel(repository)
        repository.emit(listOf(bench, squat))

        viewModel.uiState.test {
            viewModel.onQueryChange("incline")

            val state = awaitContent { it.query == "incline" }
            // The parent stays visible — otherwise the matched variant would
            // have nothing to hang under.
            assertEquals(listOf("Barbell Bench Press"), state.trees.map { it.root.name })
            assertEquals(listOf("Incline Barbell Bench"), state.trees.single().variants.map { it.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `repository failure surfaces the typed error, not a message`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.uiState.test {
            repository.emitFailure(DataError.Conflict)

            val state = awaitUntil<ExercisesUiState.Error>()
            assertEquals(DataError.Conflict, state.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggling archived re-subscribes with includeArchived true`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.uiState.test {
            repository.emit(listOf(bench))
            awaitContent { !it.showArchived }
            assertEquals(false, repository.lastIncludeArchived)

            viewModel.onToggleArchived()

            val state = awaitContent { it.showArchived }
            assertEquals(true, state.showArchived)
            assertEquals(true, repository.lastIncludeArchived)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `archive and restore both delegate to the repository`() = runTest {
        val viewModel = ExercisesViewModel(repository)

        viewModel.onSetArchived(ExerciseId(7), archived = true)
        viewModel.onSetArchived(ExerciseId(7), archived = false)
        advanceUntilIdle()

        assertEquals(
            listOf(ExerciseId(7) to true, ExerciseId(7) to false),
            repository.archiveCalls,
        )
    }

    /**
     * `combine` plus a `StateFlow` can emit intermediate states, so tests assert
     * on the first item that actually matters rather than on a fixed position in
     * the stream. That keeps them from breaking on an extra emission that changes
     * nothing observable.
     */
    private suspend fun ReceiveTurbine<ExercisesUiState>.awaitContent(
        predicate: (ExercisesUiState.Content) -> Boolean = { true },
    ): ExercisesUiState.Content {
        while (true) {
            val item = awaitItem()
            if (item is ExercisesUiState.Content && predicate(item)) return item
        }
    }

    private suspend inline fun <reified T : ExercisesUiState> ReceiveTurbine<ExercisesUiState>.awaitUntil(): T {
        while (true) {
            val item = awaitItem()
            if (item is T) return item
        }
    }
}
