package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.common.RemovalKind
import io.github.kebasaa.littlewardrobes.ui.common.removalFrom
import io.github.kebasaa.littlewardrobes.ui.inventory.inventoryLinks
import kotlinx.serialization.Serializable

// The tabs of a pregnancy besides its page (PregnancyRoute), which is the Timeline tab.

@Serializable
data object PregnancyWardrobeRoute

@Serializable
data object PregnancyGrowthRoute

@Serializable
data object PregnancyMilestonesRoute

/**
 * Wardrobe, Growth and Milestones of the current profile, if that is a pregnancy (PREG-10); one line in
 * ui/navigation/AppNavHost.kt. The app's frame gives them the top and the bottom bar, as for a child.
 */
fun NavGraphBuilder.pregnancyTabsGraph(navController: NavController, homeViewModel: HomeViewModel) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<PregnancyWardrobeRoute> {
        CurrentPregnancy(homeViewModel) { profile ->
            PregnancyWardrobeTab(profile, links = remember(navController) { inventoryLinks(navController) })
        }
    }
    composable<PregnancyGrowthRoute> { entry ->
        CurrentPregnancy(homeViewModel) { profile ->
            PregnancyGrowthTab(
                pregnancyId = profile.pregnancy.id,
                removal = removalFrom(entry, RemovalKind.PREGNANCY_ENTRY),
                onOpen = open,
            )
        }
    }
    composable<PregnancyMilestonesRoute> { PregnancyMilestonesTab() }
}

/** Nothing for the moment in which another profile was chosen: ui/children/AppHome.kt leaves the tab then. */
@Composable
private fun CurrentPregnancy(homeViewModel: HomeViewModel, content: @Composable (PregnancyProfile) -> Unit) {
    val home by homeViewModel.state.collectAsStateWithLifecycle()
    val profile = home?.current as? PregnancyProfile ?: return
    // Another pregnancy starts at the top again.
    key(profile.pregnancy.id) { content(profile) }
}
