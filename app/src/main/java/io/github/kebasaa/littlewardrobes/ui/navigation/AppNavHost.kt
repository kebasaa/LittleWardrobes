package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.about.aboutGraph
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.children.childrenGraph
import io.github.kebasaa.littlewardrobes.ui.common.PlaceholderScreen
import io.github.kebasaa.littlewardrobes.ui.growth.growthGraph
import io.github.kebasaa.littlewardrobes.ui.inventory.inventoryGraph
import io.github.kebasaa.littlewardrobes.ui.milestones.milestonesGraph
import io.github.kebasaa.littlewardrobes.ui.settings.settingsGraph

/**
 * Every screen of the app. Extension point (work_plan.md B2): one line per feature graph.
 * A feature that takes over a placeholder's route deletes the placeholder line and adds its
 * `<feature>Graph(navController)` line.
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
        // Bottom tabs, until their features exist (WP-5.1).
        tabPlaceholder<TimelineRoute>(TopLevelDestination.TIMELINE.labelRes)

        // Overflow menu screens, until their features exist (WP-9.x, WP-8.2).
        screenPlaceholder<HouseholdRoute>(OverflowDestination.HOUSEHOLD.labelRes, navController)
        screenPlaceholder<BackupRoute>(OverflowDestination.BACKUP.labelRes, navController)

        // Feature graphs.
        childrenGraph(navController, homeViewModel, onOpenProfile)
        inventoryGraph(navController)
        growthGraph(navController)
        milestonesGraph(navController)
        settingsGraph(navController)
        aboutGraph(navController)
    }
}

private inline fun <reified T : Any> NavGraphBuilder.tabPlaceholder(@StringRes title: Int) {
    composable<T> { PlaceholderScreen(title = stringResource(title)) }
}

private inline fun <reified T : Any> NavGraphBuilder.screenPlaceholder(
    @StringRes title: Int,
    navController: NavController,
) {
    composable<T> { PlaceholderScreen(title = stringResource(title), onBack = { navController.navigateUp() }) }
}
