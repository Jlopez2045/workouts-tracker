package dev.xrob0t.base.feature.dashboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.core.model.ExerciseId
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

/**
 * `:app` owns both destinations, because a feature may never reach into another
 * feature.
 *
 * @param onOpenNotes the notes written about one exercise.
 * @param onOpenSettings settings, which is reached from here rather than from a
 *   sixth tab.
 */
fun NavGraphBuilder.dashboardSection(onOpenSettings: () -> Unit, onOpenNotes: (ExerciseId) -> Unit) {
    composable<DashboardRoute> {
        DashboardScreen(onOpenNotes = onOpenNotes, onOpenSettings = onOpenSettings)
    }
}
