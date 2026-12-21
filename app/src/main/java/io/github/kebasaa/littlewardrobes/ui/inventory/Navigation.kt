package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.OwnItemRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.catalogueGraph
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseViewModel
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoeSizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoeSizesRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.shoesGraph
import io.github.kebasaa.littlewardrobes.ui.navigation.WardrobeRoute
import kotlinx.serialization.Serializable

/** Everything a child still needs, by size and season (INV-06). */
@Serializable
data class StillNeededRoute(val childId: String)

/**
 * The catalogue to choose items from (ui/inventory/catalogue). For clothing and shoes with the size and
 * season that are open, for essentials without either.
 *
 * @param season the name of a `Season`.
 */
@Serializable
data class AddItemsRoute(val childId: String, val sizeKey: String? = null, val season: String? = null)

/**
 * Copying or moving to another child (ui/transfer), with the selection to start from: everything that
 * matches all the values given. Only [sizeKey] is a whole size, for example, and without any value
 * nothing is selected yet. The parents can change it there.
 *
 * The route is here because the wardrobe leads to it; ui/transfer registers its screen.
 *
 * @param season the name of a `Season`.
 * @param toChildId the child or expected baby to suggest as the receiver, if there is one to suggest.
 * @param lineIds if there are any, only these of the lines that match are selected at the start.
 * @param neutralOnly of a line with neutral and other pieces, only the neutral ones are taken (XFER-08).
 */
@Serializable
data class TransferRoute(
    val fromChildId: String,
    val sizeKey: String? = null,
    val season: String? = null,
    val categoryId: String? = null,
    val lineId: String? = null,
    val toChildId: String? = null,
    val lineIds: List<String> = emptyList(),
    val neutralOnly: Boolean = false,
)

/**
 * Where the inventory leads. [onAddItems] and [onTransfer] are null while those screens do not
 * exist, and nothing on the screen refers to them then.
 *
 * @param onEditItem opens the form to change an own item. Without it, own items are only renamed.
 * @param onShoeSizes opens a [ShoeSizesRoute] or a [ShoeSizeFormRoute], from the shoe size in the shoes view.
 * @param customise opens the dialogs to rename, note and remove. Only the screens themselves set it,
 *   with [customisedBy].
 */
class InventoryLinks(
    val onStillNeeded: (StillNeededRoute) -> Unit,
    val onAddItems: ((AddItemsRoute) -> Unit)? = null,
    val onTransfer: ((TransferRoute) -> Unit)? = null,
    val onEditItem: ((OwnItemRoute) -> Unit)? = null,
    val onShoeSizes: ((Any) -> Unit)? = null,
    internal val customise: CustomiseViewModel? = null,
) {
    /** The same links on a screen inside `CustomiseHost`, which shows the dialogs. */
    internal fun customisedBy(customise: CustomiseViewModel): InventoryLinks =
        InventoryLinks(onStillNeeded, onAddItems, onTransfer, onEditItem, onShoeSizes, customise)

    /**
     * The links of a phone with viewing only (`LocalCanChange`): only to the "still needed" view and the shoe
     * sizes, which it can look at. Without the others the screens offer no catalogue, no copying or moving and no
     * menus.
     */
    internal fun viewingOnly(): InventoryLinks = InventoryLinks(onStillNeeded, onShoeSizes = onShoeSizes)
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
        onShoeSizes = open.takeIf { graph.findNode<ShoeSizesRoute>() != null },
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
    shoesGraph(navController)
}
