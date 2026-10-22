package dev.xrob0t.base.feature.dashboard

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.dashboard.progress.LiftProgressScreen
import dev.xrob0t.base.feature.dashboard.progress.ProgressRange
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
 * One lift's progress.
 *
 * @param range the span to open on — the one the Progress screen was showing, so
 *   stepping into a lift from "1Y" does not quietly drop back to three months.
 */
@Serializable
@SerialName("progress-lift")
data class LiftProgressRoute(val exerciseId: Long, val range: ProgressRange = ProgressRange.THREE_MONTHS)

/**
 * The dashboard and the progress screens it opens.
 *
 * Progress lives here rather than in a feature of its own because it is the
 * dashboard's "is it working" question asked at length — the same history, the
 * same arithmetic, the same cards. `:app` still owns notes and settings, because
 * a feature may never reach into another feature.
 *
 * @param onOpenNotes the notes written about one exercise.
 * @param onOpenSettings settings, which is reached from here rather than from a
 *   sixth tab.
 */
fun NavGraphBuilder.dashboardSection(
    navController: NavController,
    onOpenSettings: () -> Unit,
    onOpenNotes: (ExerciseId) -> Unit,
) {
    // Single-top: a double tap on a row would otherwise stack the same screen
    // twice, and the back arrow would appear not to work.
    val openLift = { id: ExerciseId, range: ProgressRange ->
        navController.navigate(LiftProgressRoute(id.value, range)) { launchSingleTop = true }
    }

    composable<DashboardRoute> {
        DashboardScreen(
            onOpenNotes = onOpenNotes,
            onOpenSettings = onOpenSettings,
            onOpenProgress = { navController.navigate(ProgressRoute) { launchSingleTop = true } },
            onOpenLift = { openLift(it, ProgressRange.THREE_MONTHS) },
        )
    }
    composable<ProgressRoute> {
        ProgressScreen(onBack = { navController.popBackStack() }, onOpenLift = openLift)
    }
    composable<LiftProgressRoute> {
        LiftProgressScreen(onBack = { navController.popBackStack() })
    }
}
