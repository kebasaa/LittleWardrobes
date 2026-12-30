package io.github.kebasaa.littlewardrobes.ui.support

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SupportRoute

/** The donations' graph, registered with one line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.supportGraph(navController: NavController) {
    composable<SupportRoute> {
        SupportScreen(onBack = { navController.navigateUp() })
    }
}
