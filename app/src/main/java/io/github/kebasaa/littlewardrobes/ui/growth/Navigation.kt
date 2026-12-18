package io.github.kebasaa.littlewardrobes.ui.growth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.growth.charts.GrowthCharts
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.MeasurementFormScreen
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.ClothingSizesScreen
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.SizeFormScreen
import io.github.kebasaa.littlewardrobes.ui.navigation.GrowthRoute
import kotlinx.serialization.Serializable

/**
 * Adds a measurement, or opens [measurementId] with its photos. A screen that leads here with an ID
 * has to offer the undo of a removal, see [removalFrom].
 */
@Serializable
data class MeasurementFormRoute(val childId: String, val measurementId: String? = null)

/** All clothing sizes the parents recorded for a child. */
@Serializable
data class ClothingSizesRoute(val childId: String)

/** Records a clothing size, or opens [recordId]. For the undo, see [MeasurementFormRoute]. */
@Serializable
data class SizeFormRoute(val childId: String, val recordId: String? = null)

/** The Growth tab and the screens it leads to; one line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.growthGraph(navController: NavController) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<GrowthRoute> { entry ->
        GrowthScreen(
            onOpen = open,
            removal = removalFrom(entry),
            charts = { state -> GrowthCharts(state, onOpen = open) },
        )
    }
    composable<MeasurementFormRoute> {
        MeasurementFormScreen(
            onBack = { navController.navigateUp() },
            onRemoved = navController::returnWithRemoval,
        )
    }
    composable<ClothingSizesRoute> { entry ->
        ClothingSizesScreen(
            childId = entry.toRoute<ClothingSizesRoute>().childId,
            onOpen = open,
            onBack = { navController.navigateUp() },
            removal = removalFrom(entry),
        )
    }
    composable<SizeFormRoute> {
        SizeFormScreen(
            onBack = { navController.navigateUp() },
            onRemoved = navController::returnWithRemoval,
        )
    }
}

private const val REMOVED_ID = "growth.removedId"

/** What the form that returned to the screen of [entry] has removed, for [UndoRemoval]. */
@Composable
internal fun removalFrom(entry: NavBackStackEntry): Removal {
    val ids = remember(entry) { entry.savedStateHandle.getStateFlow<String?>(REMOVED_ID, null) }
    val id by ids.collectAsStateWithLifecycle()
    return Removal(id) { entry.savedStateHandle.set<String?>(REMOVED_ID, null) }
}

/** Closes a form and tells the screen before it that the form has removed the row [id]. */
private fun NavController.returnWithRemoval(id: String) {
    previousBackStackEntry?.savedStateHandle?.set(REMOVED_ID, id)
    navigateUp()
}
