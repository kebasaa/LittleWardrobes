package io.github.kebasaa.littlewardrobes.ui.milestones

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneFormScreen
import io.github.kebasaa.littlewardrobes.ui.milestones.record.OwnMilestoneScreen
import io.github.kebasaa.littlewardrobes.ui.milestones.reference.MilestoneComparison
import io.github.kebasaa.littlewardrobes.ui.milestones.reference.TypicalNow
import io.github.kebasaa.littlewardrobes.ui.navigation.MilestonesRoute
import kotlinx.serialization.Serializable

/**
 * Records that a child reached the milestone [definitionKey] (`MilestoneRecordEntity.definitionKey`),
 * or opens the record [recordId] with its photos. A screen that leads here with a record has to offer
 * the undo of a removal, see [milestoneRemovalFrom].
 */
@Serializable
data class MilestoneFormRoute(val childId: String, val definitionKey: String, val recordId: String? = null)

/**
 * Adds a milestone of the parents' own and goes on to record it for [childId], or changes
 * [milestoneId].
 *
 * @param name what they searched for and did not find.
 * @param domain name of the `MilestoneDomain` to start with.
 */
@Serializable
data class OwnMilestoneRoute(
    val childId: String,
    val milestoneId: String? = null,
    val name: String = "",
    val domain: String? = null,
)

/** The Milestones tab and the screens it leads to; one line in ui/navigation/AppNavHost.kt. */
fun NavGraphBuilder.milestonesGraph(navController: NavController) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<MilestonesRoute> { entry ->
        MilestonesScreen(
            onOpen = open,
            removal = milestoneRemovalFrom(entry),
            upcoming = { state ->
                TypicalNow(
                    state = state,
                    onOpen = { key -> open(MilestoneFormRoute(state.child.id, MilestoneRecordEntity.builtInKey(key))) },
                )
            },
        )
    }
    composable<MilestoneFormRoute> { entry ->
        val isNew = remember(entry) { entry.toRoute<MilestoneFormRoute>().recordId == null }
        MilestoneFormScreen(
            onBack = { navController.navigateUp() },
            onRemoved = { recordId ->
                navController.previousBackStackEntry?.savedStateHandle?.set(REMOVED_ID, recordId)
                navController.navigateUp()
            },
            comparison = { milestone -> MilestoneComparison(milestone, isNew) },
        )
    }
    composable<OwnMilestoneRoute> {
        OwnMilestoneScreen(
            onBack = { navController.navigateUp() },
            onAdded = { childId, milestoneId ->
                navController.navigate(MilestoneFormRoute(childId, MilestoneRecordEntity.customKey(milestoneId))) {
                    // Back leads to the list, not to the form of a milestone that exists by now.
                    popUpTo<OwnMilestoneRoute> { inclusive = true }
                }
            },
        )
    }
}

private const val REMOVED_ID = "milestones.removedId"

/** The record that the form which returned to the screen of [entry] has removed, for `UndoRemoval`. */
@Composable
internal fun milestoneRemovalFrom(entry: NavBackStackEntry): Removal {
    val ids = remember(entry) { entry.savedStateHandle.getStateFlow<String?>(REMOVED_ID, null) }
    val id by ids.collectAsStateWithLifecycle()
    return Removal(id) { entry.savedStateHandle.set<String?>(REMOVED_ID, null) }
}
