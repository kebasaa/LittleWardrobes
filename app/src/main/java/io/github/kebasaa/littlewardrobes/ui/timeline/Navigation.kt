package io.github.kebasaa.littlewardrobes.ui.timeline

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.growth.removalFrom
import io.github.kebasaa.littlewardrobes.ui.milestones.milestoneRemovalFrom
import io.github.kebasaa.littlewardrobes.ui.navigation.TimelineRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.TimelineScreen

/**
 * The Timeline tab; one line in ui/navigation/AppNavHost.kt. The screens of its entries belong to
 * their features (`routeOf` in feed/TimelineScreen.kt).
 *
 * Extension point: the graphs of `ui/timeline/photos/` and `ui/timeline/events/` (WP-5.2) are called
 * from here, their forms add a line to `removals`, and `addButton` gets what adds a photo or an event.
 */
fun NavGraphBuilder.timelineGraph(navController: NavController) {
    composable<TimelineRoute> { entry ->
        TimelineScreen(
            onOpen = { route -> navController.navigate(route) { launchSingleTop = true } },
            removals = listOf(removalFrom(entry), milestoneRemovalFrom(entry)),
        )
    }
}
