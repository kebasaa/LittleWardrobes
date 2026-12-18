package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.children.ProfileSelectionRoute
import kotlinx.serialization.Serializable

/** Choosing a child or pregnancy to delete for good, from the overflow menu. */
@Serializable
data object RemoveChildRoute

/** One line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.removeChildGraph(navController: NavController) {
    composable<RemoveChildRoute> {
        RemoveChildScreen(
            onBack = { navController.navigateUp() },
            // To the list of those that are left, also from a screen of the one that is gone. Without any,
            // ui/children/AppHome.kt goes on to the welcome screen.
            onRemoved = {
                if (!navController.popBackStack<ProfileSelectionRoute>(inclusive = false)) navController.navigateUp()
            },
        )
    }
}
