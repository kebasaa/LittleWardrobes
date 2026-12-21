package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.children.ChildFormRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute

/**
 * Copying and moving to another child, with one line in ui/navigation/AppNavHost.kt. The route is in
 * ui/inventory/Navigation.kt, because the wardrobe leads here; registering it makes the entries in the
 * wardrobe's menus appear.
 */
fun NavGraphBuilder.transferGraph(navController: NavController) {
    composable<TransferRoute> { entry ->
        ChangeScreen(onBack = { navController.navigateUp() }) {
            TransferScreen(
                route = entry.toRoute<TransferRoute>(),
                onAddChild = { navController.navigate(ChildFormRoute()) { launchSingleTop = true } },
                onBack = { navController.navigateUp() },
            )
        }
    }
}
