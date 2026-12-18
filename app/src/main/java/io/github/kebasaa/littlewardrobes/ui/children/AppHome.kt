package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.kebasaa.littlewardrobes.data.repo.ProfilesState
import io.github.kebasaa.littlewardrobes.ui.common.ChildSwitcher
import io.github.kebasaa.littlewardrobes.ui.navigation.AppShell
import io.github.kebasaa.littlewardrobes.ui.navigation.TopLevelDestination
import io.github.kebasaa.littlewardrobes.ui.navigation.WardrobeRoute
import kotlinx.coroutines.launch

/**
 * The app from its start (NAV-01, NAV-02): the welcome screen without a child, the wardrobe of the
 * only child, or the selection of several. Until the database has been read, only the window's
 * background is shown.
 *
 * If the current child disappears while the app runs (archived, or removed by a sync), the main
 * sections give way to whichever of these screens is right then.
 */
@Composable
fun AppHome(viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val home = state ?: return

    val navController = rememberNavController()
    val startDestination = remember { startRoute(home) }
    val scope = rememberCoroutineScope()

    AppShell(
        navController = navController,
        startDestination = startDestination,
        homeViewModel = viewModel,
        onOpenProfile = { key ->
            scope.launch {
                viewModel.open(key)
                navController.startAgainAt(WardrobeRoute)
            }
        },
        childAvatar = {
            ChildSwitcher(
                profiles = home.profiles,
                current = home.current,
                onSelect = viewModel::select,
                onAddChild = { navController.navigate(ChildFormRoute()) { launchSingleTop = true } },
                onManageChildren = { navController.navigate(ManageChildrenRoute) { launchSingleTop = true } },
            )
        },
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    LaunchedEffect(destination?.id, home) {
        val target = destination?.let { redirectFrom(it, home) }
        if (target != null) navController.startAgainAt(target)
    }
}

/** The first screen. With several profiles the parents choose, also if one was current before. */
internal fun startRoute(home: ProfilesState): Any = when (home.profiles.size) {
    0 -> WelcomeRoute
    1 -> WardrobeRoute
    else -> ProfileSelectionRoute
}

/** Where to go if the screen no longer fits the profiles; null if it does. */
private fun redirectFrom(destination: NavDestination, home: ProfilesState): Any? {
    val onWelcome = destination.hasRoute<WelcomeRoute>()
    val onSelection = destination.hasRoute<ProfileSelectionRoute>()
    val onMainSection = TopLevelDestination.entries.any { destination.hasRoute(it.route::class) }
    return when {
        home.profiles.isEmpty() -> WelcomeRoute.takeIf { onSelection || onMainSection }
        home.current == null -> ProfileSelectionRoute.takeIf { onWelcome || onMainSection }
        // The first child has arrived, by a sync or by restoring an archived one.
        else -> WardrobeRoute.takeIf { onWelcome }
    }
}

/** Shows [route] as if the app had just started there: back leaves the app. */
private fun NavController.startAgainAt(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
