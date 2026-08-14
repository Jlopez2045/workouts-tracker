package dev.xrob0t.base.feature.exercises

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.feature.exercises.edit.ExerciseEditScreen
import dev.xrob0t.base.feature.exercises.list.ExercisesScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The Exercises tab. */
@Serializable
@SerialName("exercises")
data object ExercisesRoute

/**
 * Create or edit an exercise.
 *
 * Both ids are nullable and mean different things:
 * - [exerciseId] null ⇒ creating, non-null ⇒ editing that row.
 * - [parentId] non-null ⇒ the new row is a variant of that exercise.
 *
 * Because the route is a `@Serializable` type rather than a string template,
 * adding an argument here breaks every `navigateTo…` call site at compile time.
 */
@Serializable
@SerialName("exercise-edit")
data class ExerciseEditRoute(val exerciseId: Long? = null, val parentId: Long? = null)

// `private`: the editor is reachable only through this feature's own graph.
// Exposing a public navigateTo… before another module needs it is API surface
// with no caller.
private fun NavController.navigateToExerciseEdit(exerciseId: Long? = null, parentId: Long? = null) =
    navigate(route = ExerciseEditRoute(exerciseId = exerciseId, parentId = parentId))

fun NavGraphBuilder.exercisesSection(navController: NavController) {
    composable<ExercisesRoute> {
        ExercisesScreen(
            onCreateExercise = { navController.navigateToExerciseEdit() },
            onEditExercise = { navController.navigateToExerciseEdit(exerciseId = it.value) },
            onAddVariant = { navController.navigateToExerciseEdit(parentId = it.value) },
        )
    }
    composable<ExerciseEditRoute> {
        ExerciseEditScreen(onDone = { navController.popBackStack() })
    }
}
