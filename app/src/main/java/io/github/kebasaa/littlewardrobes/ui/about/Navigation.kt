package io.github.kebasaa.littlewardrobes.ui.about

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.support.SupportRoute
import kotlinx.serialization.Serializable

@Serializable
data object AboutRoute

/**
 * The about feature's graph: the example of the registration pattern (work_plan.md B2). Each
 * feature defines its routes and `fun NavGraphBuilder.<feature>Graph(navController)` in its own
 * ui/<feature>/Navigation.kt; ui/navigation/AppNavHost.kt calls it with one line.
 */
fun NavGraphBuilder.aboutGraph(navController: NavController) {
    composable<AboutRoute> {
        AboutScreen(
            onBack = { navController.navigateUp() },
            onSupport = { navController.navigate(SupportRoute) { launchSingleTop = true } },
        )
    }
}
