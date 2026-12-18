package io.github.kebasaa.littlewardrobes.ui.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** The settings feature's graph, registered with one line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.settingsGraph(navController: NavController) {
    composable<SettingsRoute> {
        // navigateUp, not popBackStack: a double tap cannot pop the start destination.
        SettingsScreen(
            onBack = { navController.navigateUp() },
            onOpen = { route -> navController.navigate(route) { launchSingleTop = true } },
        )
    }
}
