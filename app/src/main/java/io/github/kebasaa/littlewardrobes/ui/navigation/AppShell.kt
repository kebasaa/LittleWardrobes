package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel
import io.github.kebasaa.littlewardrobes.ui.common.AddPlaceHolder
import io.github.kebasaa.littlewardrobes.ui.common.LocalAddPlace
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.ProfileHeader
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRoute
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncIndicator
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncWhileOpen
import io.github.kebasaa.littlewardrobes.ui.theme.LocalProfileColorNumber

/**
 * The app's frame (work_plan.md B2 "Main navigation"): on the four main sections of a child or a
 * pregnancy a header in its colour with who it is and the overflow menu, and the bottom bar with the "+"; other
 * screens bring their own top bar with a back arrow (ui/common/SecondaryScreenScaffold).
 *
 * ui/children/AppHome.kt decides where the app starts and fills [switcher], the start of the header,
 * with the child switcher.
 *
 * @param onRemoveProfile "Remove child" was chosen, for the current child or pregnancy.
 */
@Composable
fun AppShell(
    navController: NavHostController,
    startDestination: Any,
    homeViewModel: HomeViewModel,
    onOpenProfile: (ProfileKey) -> Unit,
    onRemoveProfile: () -> Unit,
    switcher: @Composable () -> Unit,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val tabOfChild = TopLevelDestination.entries.firstOrNull { destination?.isInHierarchyOf(it.route) == true }
    val tabOfPregnancy =
        TopLevelDestination.entries.firstOrNull { destination?.isInHierarchyOf(it.pregnancyRoute) == true }
    val topLevel = tabOfChild ?: tabOfPregnancy
    val home by homeViewModel.state.collectAsStateWithLifecycle()
    val current = home?.current
    val addPlace = remember { AddPlaceHolder() }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    val canAdd = LocalCanChange.current && current != null
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }
    SyncWhileOpen()

    CompositionLocalProvider(
        LocalProfileColorNumber provides (current?.colorNumber ?: 0),
        LocalAddPlace provides addPlace,
    ) {
        Scaffold(
            topBar = {
                if (topLevel != null) {
                    ProfileHeader(switcher = switcher) {
                        SyncIndicator(onClick = { open(HouseholdRoute) })
                        OverflowMenu(onSelect = { open(it.route) }, onRemoveProfile = onRemoveProfile)
                    }
                }
            },
            bottomBar = {
                if (topLevel != null) {
                    MainBottomBar(
                        selected = topLevel,
                        onSelect = { navController.navigateToTopLevel(it, isOfPregnancy = tabOfPregnancy != null) },
                        addDescription = stringResource(
                            R.string.add_description,
                            current?.let { profileLabel(it) }.orEmpty(),
                        ),
                        onAdd = if (canAdd) ({ isAdding = true }) else null,
                    )
                }
            },
            // The bars handle the system bar insets; screens without the bars handle their own.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            AppNavHost(
                navController = navController,
                startDestination = startDestination,
                homeViewModel = homeViewModel,
                onOpenProfile = onOpenProfile,
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .then(
                        // In landscape beside the navigation bar and the camera: the tabs do not know of them.
                        if (topLevel != null) {
                            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        if (isAdding && canAdd && current != null && topLevel != null) {
            AddSheet(
                profile = current,
                tab = topLevel,
                place = addPlace.place,
                onOpen = open,
                onOpenMilestones = {
                    navController.navigateToTopLevel(TopLevelDestination.MILESTONES, isOfPregnancy = false)
                },
                onClose = { isAdding = false },
            )
        }
    }
}

/** Switches tabs keeping one back stack per tab, as Material's bottom navigation does. */
private fun NavController.navigateToTopLevel(destination: TopLevelDestination, isOfPregnancy: Boolean) {
    navigate(if (isOfPregnancy) destination.pregnancyRoute else destination.route) {
        // Not the graph's start destination, which is the list of the children.
        if (isOfPregnancy) {
            popUpTo<PregnancyRoute> { saveState = true }
        } else {
            popUpTo<WardrobeRoute> { saveState = true }
        }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavDestination.isInHierarchyOf(route: Any): Boolean = hierarchy.any { it.hasRoute(route::class) }

/**
 * Also on the start screens (ui/children/).
 *
 * @param onRemoveProfile adds "Remove child" at the end; null where no child or pregnancy is open.
 */
@Composable
fun OverflowMenu(onSelect: (OverflowDestination) -> Unit, onRemoveProfile: (() -> Unit)? = null) {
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
            // Not on a phone with viewing only.
            if (onRemoveProfile != null && LocalCanChange.current) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_remove_child)) },
                    onClick = {
                        expanded = false
                        onRemoveProfile()
                    },
                )
            }
        }
    }
}
