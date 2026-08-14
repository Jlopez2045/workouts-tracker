package dev.xrob0t.base.feature.dashboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.core.model.ExerciseId
import kotlinx.serialization.Serializable

/** The Dashboard tab, and the app's start destination. */
@Serializable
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
