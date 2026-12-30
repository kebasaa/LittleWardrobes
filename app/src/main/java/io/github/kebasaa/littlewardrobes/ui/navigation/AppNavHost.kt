package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.about.aboutGraph
import io.github.kebasaa.littlewardrobes.ui.backup.backupGraph
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.children.childrenGraph
import io.github.kebasaa.littlewardrobes.ui.growth.growthGraph
import io.github.kebasaa.littlewardrobes.ui.inventory.inventoryGraph
import io.github.kebasaa.littlewardrobes.ui.milestones.milestonesGraph
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyGraph
import io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs.pregnancyTabsGraph
import io.github.kebasaa.littlewardrobes.ui.settings.settingsGraph
import io.github.kebasaa.littlewardrobes.ui.support.supportGraph
import io.github.kebasaa.littlewardrobes.ui.sync.householdGraph
import io.github.kebasaa.littlewardrobes.ui.timeline.timelineGraph
import io.github.kebasaa.littlewardrobes.ui.transfer.transferGraph

/**
 * Every screen of the app. Extension point (work_plan.md B2): one line per feature graph.
 * A feature adds its `<feature>Graph(navController)` line. (The last placeholder, of the Household
 * screen, went with WP-9.2; `ui/common/PlaceholderScreen` is there for the next one.)
 *
 * [startDestination] depends on the profiles (ui/children/AppHome.kt).
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    startDestination: Any,
    homeViewModel: HomeViewModel,
    onOpenProfile: (ProfileKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {
        // Feature graphs.
        childrenGraph(navController, homeViewModel, onOpenProfile)
        inventoryGraph(navController)
        transferGraph(navController)
        timelineGraph(navController)
        growthGraph(navController)
        milestonesGraph(navController)
        pregnancyGraph(navController, homeViewModel, onOpenProfile)
        pregnancyTabsGraph(navController, homeViewModel)
        settingsGraph(navController)
        backupGraph(navController)
        householdGraph(navController)
        supportGraph(navController)
        aboutGraph(navController)
    }
}
