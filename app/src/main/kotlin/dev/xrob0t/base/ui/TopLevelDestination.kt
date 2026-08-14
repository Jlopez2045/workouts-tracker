package dev.xrob0t.base.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import dev.xrob0t.base.R
import dev.xrob0t.base.feature.dashboard.DashboardRoute
import dev.xrob0t.base.feature.exercises.ExercisesRoute
import dev.xrob0t.base.feature.notes.NotesRoute
import dev.xrob0t.base.feature.routines.RoutinesRoute
import dev.xrob0t.base.feature.session.HistoryRoute
import kotlin.reflect.KClass

/**
 * The bottom navigation bar's tabs.
 *
 * Adding a tab is a constant here plus a `NavGraphBuilder` extension in the
 * feature module — the bar, the selected-state logic and the back-stack handling
 * never change.
 *
 * Five, and Settings is deliberately not one of them. A bottom bar stops being
 * scannable past five, and settings is the one destination here that is visited
 * rarely and on purpose — it sits in the dashboard's app bar instead, which is
 * where a rarely-used destination belongs.
 */
enum class TopLevelDestination(@param:StringRes val labelRes: Int, val icon: ImageVector, val route: Any) {
    DASHBOARD(
        labelRes = R.string.tab_dashboard,
        icon = Icons.Default.Home,
        route = DashboardRoute,
    ),
    EXERCISES(
        labelRes = R.string.tab_exercises,
        icon = Icons.AutoMirrored.Filled.List,
        route = ExercisesRoute,
    ),
    ROUTINES(
        labelRes = R.string.tab_routines,
        icon = Icons.Default.DateRange,
        route = RoutinesRoute,
    ),
    HISTORY(
        labelRes = R.string.tab_history,
        icon = Icons.Default.Star,
        route = HistoryRoute,
    ),
    NOTES(
        labelRes = R.string.tab_notes,
        icon = Icons.Default.Create,
        route = NotesRoute,
    ),
    ;

    /**
     * Derived rather than stored: every route is a `@Serializable` object, so
     * carrying both the instance and its class was two fields that could drift
     * out of agreement.
     */
    val routeClass: KClass<*> get() = route::class
}
