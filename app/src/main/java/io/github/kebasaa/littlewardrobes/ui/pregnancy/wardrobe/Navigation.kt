package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.inventory.inventoryLinks
import kotlinx.serialization.Serializable

/** The wardrobe of an expected baby, with a back arrow. Only for one that its pregnancy counts now. */
@Serializable
data class BabyWardrobeRoute(val childId: String)

/** Gender, sizes and seasons of an expected baby, from its wardrobe. */
@Serializable
data class BabyOptionsRoute(val childId: String)

/** The screens of the wardrobe before the birth; one line in ui/pregnancy/Navigation.kt. */
internal fun NavGraphBuilder.babyWardrobeGraph(navController: NavController) {
    composable<BabyWardrobeRoute> { entry ->
        val childId = entry.toRoute<BabyWardrobeRoute>().childId
        BabyWardrobeScreen(
            childId = childId,
            links = remember(navController) { inventoryLinks(navController) },
            onOptions = { navController.navigate(BabyOptionsRoute(childId)) { launchSingleTop = true } },
            onBack = { navController.navigateUp() },
        )
    }
    composable<BabyOptionsRoute> { entry ->
        ChangeScreen(onBack = { navController.navigateUp() }) {
            BabyOptionsScreen(
                childId = entry.toRoute<BabyOptionsRoute>().childId,
                onBack = { navController.navigateUp() },
            )
        }
    }
}
