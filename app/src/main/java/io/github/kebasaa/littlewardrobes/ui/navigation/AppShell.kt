package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.kebasaa.littlewardrobes.R

/**
 * The app's frame (work_plan.md B2 "Main navigation"): on the four main sections a top bar
 * with the current child's avatar and the overflow menu, and the bottom bar; other screens
 * bring their own top bar with a back arrow (ui/common/SecondaryScreenScaffold).
 *
 * [childAvatar] is the top bar's avatar slot; WP-1.4 passes the child switcher here.
 */
@Composable
fun AppShell(
    navController: NavHostController = rememberNavController(),
    childAvatar: @Composable () -> Unit = { ChildAvatarPlaceholder() },
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // Before the NavHost has its first entry, the start destination (the first tab) is shown.
    val topLevel = if (destination == null) {
        TopLevelDestination.entries.first()
    } else {
        TopLevelDestination.entries.firstOrNull { destination.isInHierarchyOf(it) }
    }

    Scaffold(
        topBar = {
            if (topLevel != null) {
                MainTopBar(
                    title = stringResource(topLevel.labelRes),
                    childAvatar = childAvatar,
                    onOverflowItem = { navController.navigate(it.route) { launchSingleTop = true } },
                )
            }
        },
        bottomBar = {
            if (topLevel != null) {
                MainBottomBar(selected = topLevel, onSelect = navController::navigateToTopLevel)
            }
        },
        // The bars handle the system bar insets; screens without the bars handle their own.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        AppNavHost(
            navController = navController,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        )
    }
}

/** Switches tabs keeping one back stack per tab, as Material's bottom navigation does. */
fun NavController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavDestination.isInHierarchyOf(destination: TopLevelDestination): Boolean =
    hierarchy.any { it.hasRoute(destination.route::class) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar(
    title: String,
    childAvatar: @Composable () -> Unit,
    onOverflowItem: (OverflowDestination) -> Unit,
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = childAvatar,
        actions = { OverflowMenu(onOverflowItem) },
    )
}

@Composable
private fun OverflowMenu(onSelect: (OverflowDestination) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            OverflowDestination.entries.forEach { item ->
                DropdownMenuItem(
                    text = { Text(stringResource(item.labelRes)) },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun MainBottomBar(
    selected: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
) {
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = destination == selected,
                onClick = { onSelect(destination) },
                // The label names the item for TalkBack, so the icon needs no description.
                icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                label = { Text(stringResource(destination.labelRes)) },
            )
        }
    }
}

/** The avatar slot before child profiles exist (WP-1.4 replaces it with the child switcher). */
@Composable
fun ChildAvatarPlaceholder() {
    IconButton(onClick = {}, enabled = false) {
        Icon(
            painter = painterResource(R.drawable.ic_child_placeholder),
            contentDescription = stringResource(R.string.switch_child),
        )
    }
}
