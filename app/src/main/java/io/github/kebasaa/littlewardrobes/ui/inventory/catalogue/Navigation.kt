package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import kotlinx.serialization.Serializable

/**
 * The form for an item of the parents' own (INV-09), which is added to the same place as in
 * [AddItemsRoute].
 *
 * @param name what they searched for and did not find.
 */
@Serializable
internal data class OwnItemRoute(
    val childId: String,
    val sizeKey: String? = null,
    val season: String? = null,
    val name: String = "",
)

private fun placeOf(sizeKey: String?, season: String?) = InventoryPlace(sizeKey, season?.let(Season::valueOf))

/** The catalogue and the form for an own item; one line in ui/inventory/Navigation.kt. */
internal fun NavGraphBuilder.catalogueGraph(navController: NavController) {
    composable<AddItemsRoute> { entry ->
        val route = entry.toRoute<AddItemsRoute>()
        AddItemsScreen(
            childId = route.childId,
            place = placeOf(route.sizeKey, route.season),
            onOwnItem = { name ->
                navController.navigate(OwnItemRoute(route.childId, route.sizeKey, route.season, name)) {
                    launchSingleTop = true
                }
            },
            onBack = { navController.navigateUp() },
        )
    }
    composable<OwnItemRoute> { entry ->
        val route = entry.toRoute<OwnItemRoute>()
        OwnItemScreen(
            childId = route.childId,
            place = placeOf(route.sizeKey, route.season),
            initialName = route.name,
            onBack = { navController.navigateUp() },
        )
    }
}
