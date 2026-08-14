package dev.xrob0t.base.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Settings, reached from the dashboard's app bar rather than from a tab. */
@Serializable
@SerialName("settings")
data object SettingsRoute

fun NavGraphBuilder.settingsSection(onBack: () -> Unit) {
    composable<SettingsRoute> { SettingsScreen(onBack = onBack) }
}
