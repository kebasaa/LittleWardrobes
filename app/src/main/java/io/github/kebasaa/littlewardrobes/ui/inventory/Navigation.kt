package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.OwnItemRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.catalogueGraph
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseViewModel
import io.github.kebasaa.littlewardrobes.ui.navigation.WardrobeRoute
import kotlinx.serialization.Serializable

/** Everything a child still needs, by size and season (INV-06). */
@Serializable
data class StillNeededRoute(val childId: String)

/**
 * The catalogue to choose items from (ui/inventory/catalogue). For clothing with the size and
 * season that are open, for essentials without either.
 *
 * @param season the name of a `Season`.
 */
@Serializable
data class AddItemsRoute(val childId: String, val sizeKey: String? = null, val season: String? = null)

// The next screen belongs to a later work package, but the wardrobe leads to it. As in
// ui/navigation/Destinations.kt, the feature registers the composable for the route in its own
// graph. As soon as it does, the buttons that open it appear by themselves (InventoryLinks).

/**
 * Copying or moving to another child (WP-7.1), with the selection to start from: everything that
 * matches all the values given. Only [sizeKey] is a whole size, for example.
 *
 * @param season the name of a `Season`.
 */
@Serializable
data class TransferRoute(
    val fromChildId: String,
    val sizeKey: String? = null,
    val season: String? = null,
    val categoryId: String? = null,
    val lineId: String? = null,
)

/**
 * Where the inventory leads. [onAddItems] and [onTransfer] are null while those screens do not
 * exist, and nothing on the screen refers to them then.
 *
 * @param onEditItem opens the form to change an own item. Without it, own items are only renamed.
 * @param customise opens the dialogs to rename, note and remove. Only the screens themselves set it,
 *   with [customisedBy].
 */
class InventoryLinks(
    val onStillNeeded: (StillNeededRoute) -> Unit,
    val onAddItems: ((AddItemsRoute) -> Unit)? = null,
    val onTransfer: ((TransferRoute) -> Unit)? = null,
    val onEditItem: ((OwnItemRoute) -> Unit)? = null,
    internal val customise: CustomiseViewModel? = null,
) {
    /** The same links on a screen inside `CustomiseHost`, which shows the dialogs. */
    internal fun customisedBy(customise: CustomiseViewModel): InventoryLinks =
        InventoryLinks(onStillNeeded, onAddItems, onTransfer, onEditItem, customise)
}

/** The links of [InventoryScreen] and [StillNeededScreen], wherever they are shown (also WP-5.5). */
fun inventoryLinks(navController: NavController): InventoryLinks {
    val graph = navController.graph
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }
    return InventoryLinks(
        onStillNeeded = open,
        onAddItems = open.takeIf { graph.findNode<AddItemsRoute>() != null },
        onTransfer = open.takeIf { graph.findNode<TransferRoute>() != null },
        onEditItem = open.takeIf { graph.findNode<OwnItemRoute>() != null },
    )
}

/** The Wardrobe tab and the screens it leads to; one line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.inventoryGraph(navController: NavController) {
    composable<WardrobeRoute> {
        WardrobeScreen(links = remember(navController) { inventoryLinks(navController) })
    }
    composable<StillNeededRoute> { entry ->
        StillNeededScreen(
            childId = entry.toRoute<StillNeededRoute>().childId,
            links = remember(navController) { inventoryLinks(navController) },
            onBack = { navController.navigateUp() },
        )
    }
    catalogueGraph(navController)
}
