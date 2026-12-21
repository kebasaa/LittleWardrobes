package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.backup.ImportRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowDestination
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyFormRoute
import io.github.kebasaa.littlewardrobes.ui.sync.JoinRoute
import kotlinx.serialization.Serializable

@Serializable
data object WelcomeRoute

@Serializable
data object ProfileSelectionRoute

/** Creates a child, or edits [childId]. */
@Serializable
data class ChildFormRoute(val childId: String? = null)

@Serializable
data object ManageChildrenRoute

/**
 * The start screens and the child profiles, registered with one line in
 * ui/navigation/AppNavHost.kt. [onOpenProfile] makes a profile the current one and shows it.
 */
fun NavGraphBuilder.childrenGraph(
    navController: NavController,
    homeViewModel: HomeViewModel,
    onOpenProfile: (ProfileKey) -> Unit,
) {
    val addChild: () -> Unit = { navController.navigate(ChildFormRoute()) { launchSingleTop = true } }
    val addPregnancy: () -> Unit = { navController.navigate(PregnancyFormRoute()) { launchSingleTop = true } }
    val manageChildren: () -> Unit = { navController.navigate(ManageChildrenRoute) { launchSingleTop = true } }
    val openOverflow: (OverflowDestination) -> Unit = {
        navController.navigate(it.route) { launchSingleTop = true }
    }

    composable<WelcomeRoute> {
        WelcomeScreen(
            onAddChild = addChild,
            onAddPregnancy = addPregnancy,
            onImport = { navController.navigate(ImportRoute) { launchSingleTop = true } },
            onJoinHousehold = { navController.navigate(JoinRoute) { launchSingleTop = true } },
            onManageChildren = manageChildren,
            onOverflowItem = openOverflow,
        )
    }
    composable<ProfileSelectionRoute> {
        val state by homeViewModel.state.collectAsStateWithLifecycle()
        ProfileSelectionScreen(
            profiles = state?.profiles.orEmpty(),
            onSelect = onOpenProfile,
            onAddChild = addChild,
            onAddPregnancy = addPregnancy,
            onJoinHousehold = { navController.navigate(JoinRoute) { launchSingleTop = true } },
            onManageChildren = manageChildren,
            onOverflowItem = openOverflow,
        )
    }
    composable<ChildFormRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ChildFormScreen(
                onBack = { navController.navigateUp() },
                onCreated = onOpenProfile,
                onOpen = { route -> navController.navigate(route) { launchSingleTop = true } },
            )
        }
    }
    // Everything on it is a change: editing, the order, restoring.
    composable<ManageChildrenRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ManageChildrenScreen(
                onBack = { navController.navigateUp() },
                onAddChild = addChild,
                onEditChild = { navController.navigate(ChildFormRoute(it)) { launchSingleTop = true } },
            )
        }
    }
}
