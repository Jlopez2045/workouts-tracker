package dev.xrob0t.base.feature.routines

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.feature.routines.edit.RoutineEditScreen
import dev.xrob0t.base.feature.routines.list.RoutinesScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The Routines tab. */
@Serializable
@SerialName("routines")
data object RoutinesRoute

/**
 * The routine editor. `routineId` null means "create".
 *
 * Sets are edited inside this screen rather than on a third route: adjusting a
 * set is the most frequent edit in the app, and a navigation hop for it would be
 * felt every session.
 */
@Serializable
@SerialName("routine-edit")
data class RoutineEditRoute(val routineId: Long? = null)

private fun NavController.navigateToRoutineEdit(routineId: Long? = null) = navigate(route = RoutineEditRoute(routineId))

fun NavGraphBuilder.routinesSection(navController: NavController, onStartWorkout: (Long) -> Unit) {
    composable<RoutinesRoute> {
        RoutinesScreen(
            onCreateRoutine = { navController.navigateToRoutineEdit() },
            onOpenRoutine = { navController.navigateToRoutineEdit(it.value) },
            onStartWorkout = onStartWorkout,
        )
    }
    composable<RoutineEditRoute> {
        RoutineEditScreen(onDone = { navController.popBackStack() })
    }
}
