package dev.xrob0t.base.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.xrob0t.base.feature.notes.NoteEditRoute
import dev.xrob0t.base.navigation.AppNavHost
import io.sentry.compose.withSentryObservableEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * The app shell: bottom navigation bar plus the nav host it drives.
 *
 * The bar is hidden on non-top-level destinations (the exercise editor), so a
 * full-screen form is not competing with tabs for the thumb.
 *
 * The controller is wrapped for telemetry at its default argument rather than at
 * the `NavHost`, so a caller passing its own controller — the instrumented tests
 * do — gets an uninstrumented one and no transactions are opened for a test run.
 *
 * @param imports files and text handed over by other apps, one destination per
 *   Intent. Collected here rather than in the Activity because this is where the
 *   controller lives, and navigating is the only thing an import needs.
 */
@Composable
fun AppScaffold(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberObservedNavController(),
    imports: Flow<NoteEditRoute> = emptyFlow(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBar = TopLevelDestination.entries.any { currentDestination.isOn(it) }

    LaunchedEffect(navController, imports) {
        imports.collect { navController.navigate(it) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        // Every screen below carries its own top app bar, and a top app bar
        // pads itself for the status bar. Letting this one pad for the status
        // bar as well was a second, invisible bar's worth of dead space at the
        // top of every screen in the app — and the same again at the bottom,
        // where the navigation bar already insets itself. Zero here, and the
        // component nearest the edge owns the edge.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar(modifier = Modifier.testTag("app:navbar")) {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination.isOn(destination),
                            onClick = { navController.navigateToTab(destination) },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(stringResource(destination.labelRes)) },
                            modifier = Modifier.testTag("navbar:${destination.name}"),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        AppNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

private fun NavDestination?.isOn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

/**
 * A nav controller that reports where the user went.
 *
 * Two things, both of which are otherwise absent from an Android crash report.
 * A **breadcrumb per destination**, so an issue reads "routines → session →
 * crash" instead of naming a recomposition scope. And a **transaction per
 * screen**, which is what makes screen load time and time-to-full-display
 * measurable per destination rather than once for the single Activity — in a
 * one-Activity Compose app the Activity-level numbers only ever describe the
 * dashboard.
 */
@Composable
private fun rememberObservedNavController(): NavHostController = rememberNavController().withSentryObservableEffect(
    enableNavigationBreadcrumbs = true,
    enableNavigationTracing = true,
)

/**
 * Tab switching that behaves the way users expect:
 * - `popUpTo(startDestination)` keeps the back stack from growing forever,
 * - `saveState`/`restoreState` preserve each tab's scroll position,
 * - `launchSingleTop` makes re-tapping the current tab a no-op.
 */
private fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
