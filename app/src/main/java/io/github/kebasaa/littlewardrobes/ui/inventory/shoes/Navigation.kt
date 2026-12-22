package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.common.RemovalKind
import io.github.kebasaa.littlewardrobes.ui.common.removalFrom
import io.github.kebasaa.littlewardrobes.ui.common.returnWithRemoval
import kotlinx.serialization.Serializable

/** The shoe size a child wears now and all shoe sizes the parents set (INV-14). */
@Serializable
data class ShoeSizesRoute(val childId: String)

/** Sets a shoe size, or opens [recordId]. A screen that leads here with an ID offers the undo of a removal. */
@Serializable
data class ShoeSizeFormRoute(val childId: String, val recordId: String? = null)

/**
 * The screens of the shoe sizes, reached from the shoes in the wardrobe, the Growth tab and the timeline; one line
 * in `inventoryGraph`.
 */
fun NavGraphBuilder.shoesGraph(navController: NavController) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<ShoeSizesRoute> { entry ->
        ShoeSizesScreen(
            childId = entry.toRoute<ShoeSizesRoute>().childId,
            onOpen = open,
            onBack = { navController.navigateUp() },
            removal = removalFrom(entry, RemovalKind.SHOES),
        )
    }
    composable<ShoeSizeFormRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ShoeSizeFormScreen(
                onBack = { navController.navigateUp() },
                onRemoved = { navController.returnWithRemoval(RemovalKind.SHOES, it) },
            )
        }
    }
}
