package dev.xrob0t.base.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import dev.xrob0t.base.feature.dashboard.DashboardRoute
import dev.xrob0t.base.feature.dashboard.dashboardSection
import dev.xrob0t.base.feature.exercises.exercisesSection
import dev.xrob0t.base.feature.notes.NotesForExerciseRoute
import dev.xrob0t.base.feature.notes.notesSection
import dev.xrob0t.base.feature.routines.routinesSection
import dev.xrob0t.base.feature.session.navigateToSession
import dev.xrob0t.base.feature.session.sessionSection
import dev.xrob0t.base.feature.settings.SettingsRoute
import dev.xrob0t.base.feature.settings.settingsSection

/**
 * The app's navigation graph.
 *
 * `:app` is the only module that sees every feature. Each feature contributes a
 * `NavGraphBuilder` extension, so adding a screen is one import and one line
 * here — features never depend on each other.
 */
@Composable
fun AppNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
        navController = navController,
        startDestination = DashboardRoute,
        modifier = modifier,
    ) {
        dashboardSection(
            navController = navController,
            onOpenSettings = { navController.navigate(SettingsRoute) },
            onOpenNotes = { navController.navigate(NotesForExerciseRoute(it.value)) },
        )
        exercisesSection(navController)
        routinesSection(navController) { navController.navigateToSession(it) }
        sessionSection(navController)
        notesSection(navController)
        settingsSection { navController.popBackStack() }
    }
}
