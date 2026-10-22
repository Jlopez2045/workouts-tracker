package dev.xrob0t.base.feature.dashboard

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.dashboard.progress.LiftProgressScreen
import dev.xrob0t.base.feature.dashboard.progress.ProgressScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The Dashboard tab, and the app's start destination.
 *
 * `@SerialName` is load-bearing, and every route in this app carries one.
 * Type-safe navigation derives the route pattern from the serial name, which
 * defaults to the fully-qualified class name — so without it this destination is
 * `/dev.xrob0t.base.feature.dashboard.DashboardRoute` in the back stack and,
 * more visibly, as the transaction name in every performance dashboard. Sentry's
 * guidance is that a transaction name should be a short, low-cardinality,
 * route-like identifier; `/dashboard` is that and a package path is not.
 */
@Serializable
@SerialName("dashboard")
data object DashboardRoute

/** Every lift's progress, overall and one by one. */
@Serializable
@SerialName("progress")
data object ProgressRoute

/**
 * One exercise's progress, series by series. Not ranged: a series is judged on its own blocks.
 *
 * @param exerciseOnly whether it opens pooled, as the board it was opened from was drawn.
 */
@Serializable
@SerialName("progress-lift")
data class LiftProgressRoute(val exerciseId: Long, val exerciseOnly: Boolean = false)

/**
 * The dashboard and the progress screens it opens.
 *
 * Progress lives here rather than in a feature of its own because it is the
 * dashboard's "is it working" question asked at length — the same history, the
 * same arithmetic, the same cards. `:app` still owns settings, because
 * a feature may never reach into another feature.
 *
 * @param onOpenSettings settings, which is reached from here rather than from a
 *   sixth tab.
 * @param onOpenNotes the notes written about one exercise, from its progress.
 */
fun NavGraphBuilder.dashboardSection(
    navController: NavController,
    onOpenSettings: () -> Unit,
    onOpenNotes: (ExerciseId) -> Unit,
) {
    // Single-top: a double tap on a row would otherwise stack the same screen
    // twice, and the back arrow would appear not to work.
    val openLift = { id: ExerciseId, exerciseOnly: Boolean ->
        navController.navigate(LiftProgressRoute(id.value, exerciseOnly)) { launchSingleTop = true }
    }

    composable<DashboardRoute> {
        DashboardScreen(
            onOpenSettings = onOpenSettings,
            onOpenProgress = { navController.navigate(ProgressRoute) { launchSingleTop = true } },
        )
    }
    composable<ProgressRoute> {
        ProgressScreen(onBack = { navController.popBackStack() }, onOpenLift = openLift)
    }
    composable<LiftProgressRoute> { entry ->
        val exercise = ExerciseId(entry.toRoute<LiftProgressRoute>().exerciseId)
        LiftProgressScreen(onBack = { navController.popBackStack() }, onOpenNotes = { onOpenNotes(exercise) })
    }
}
