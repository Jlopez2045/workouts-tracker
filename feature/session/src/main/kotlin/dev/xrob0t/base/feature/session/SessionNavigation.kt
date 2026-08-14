package dev.xrob0t.base.feature.session

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A live workout. Reached by starting a routine, never a tab. */
@Serializable
@SerialName("session")
data class SessionRoute(val sessionId: Long)

/** Past workouts. */
@Serializable
@SerialName("history")
data object HistoryRoute

fun NavController.navigateToSession(sessionId: Long) = navigate(SessionRoute(sessionId))

fun NavGraphBuilder.sessionSection(navController: NavController) {
    composable<SessionRoute> {
        SessionScreen(onDone = { navController.popBackStack() })
    }
    composable<HistoryRoute> {
        HistoryScreen(onOpenSession = { navController.navigateToSession(it.value) })
    }
}
