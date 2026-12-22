package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import kotlinx.serialization.Serializable

/**
 * The form for an item of the parents' own (INV-09), which is added to the same place as in
 * [AddItemsRoute].
 *
 * @param name what they searched for and did not find.
 * @param itemId an own item to change instead of adding one; the place then says only whether it is
 *   clothing or an essential.
 */
@Serializable
data class OwnItemRoute(
    val childId: String,
    val sizeKey: String? = null,
    val season: String? = null,
    val name: String = "",
    val itemId: String? = null,
)

private fun placeOf(sizeKey: String?, season: String?) = InventoryPlace(sizeKey, season?.let(Season::valueOf))

/** The catalogue and the form for an own item; one line in ui/inventory/Navigation.kt. */
internal fun NavGraphBuilder.catalogueGraph(navController: NavController) {
    composable<AddItemsRoute> { entry ->
        val route = entry.toRoute<AddItemsRoute>()
        val openForm = { form: OwnItemRoute -> navController.navigate(form) { launchSingleTop = true } }
        ChangeScreen(onBack = { navController.navigateUp() }) {
            AddItemsScreen(
                childId = route.childId,
                place = placeOf(route.sizeKey, route.season),
                onOwnItem = { name, place ->
                    openForm(OwnItemRoute(route.childId, place.sizeKey, place.season?.name, name))
                },
                onEditItem = { itemId, place ->
                    openForm(OwnItemRoute(route.childId, place.sizeKey, place.season?.name, itemId = itemId))
                },
                onBack = { navController.navigateUp() },
            )
        }
    }
    composable<OwnItemRoute> { entry ->
        val route = entry.toRoute<OwnItemRoute>()
        ChangeScreen(onBack = { navController.navigateUp() }) {
            OwnItemScreen(
                childId = route.childId,
                place = placeOf(route.sizeKey, route.season),
                itemId = route.itemId,
                initialName = route.name,
                onBack = { navController.navigateUp() },
            )
        }
    }
}
