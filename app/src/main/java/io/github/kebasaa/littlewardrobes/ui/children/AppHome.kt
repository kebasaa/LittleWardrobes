package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.repo.ProfilesState
import io.github.kebasaa.littlewardrobes.notifications.SizeRequest
import io.github.kebasaa.littlewardrobes.ui.common.ChildSwitcher
import io.github.kebasaa.littlewardrobes.ui.growth.ClothingSizesRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.ClothingViewModel
import io.github.kebasaa.littlewardrobes.ui.navigation.AppShell
import io.github.kebasaa.littlewardrobes.ui.navigation.TopLevelDestination
import io.github.kebasaa.littlewardrobes.ui.navigation.WardrobeRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyFormRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthReminder
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotoFormRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotosRoute
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The app from its start (NAV-01, NAV-02): the welcome screen without a profile, the wardrobe of the
 * only child or the page of the only pregnancy (PREG-10), or the selection of several. Until the
 * database has been read, only the window's background is shown.
 *
 * If the current profile changes while the app runs (another one chosen in the switcher, a child
 * archived, a pregnancy closed, something removed by a sync), the main sections and the page of the
 * pregnancy give way to whichever of these screens is right then. So do the screens that only show what was
 * recorded for a child that is no longer a profile. A form stays until it is left: something may be typed in.
 *
 * Around the due date, [BirthReminder] asks on top of these screens whether to enter the birth.
 *
 * @param photoRequest the ID of a child whose photo reminder was tapped: its empty photo form opens on
 *   top, as soon as there are screens. Not if the child was archived or removed since.
 * @param sizeRequest the size of a size reminder that was tapped: the wardrobe of its child opens on it,
 *   under the same conditions. A form that is open stays below it.
 */
@Composable
fun AppHome(
    photoRequest: String? = null,
    onPhotoRequestHandled: () -> Unit = {},
    sizeRequest: SizeRequest? = null,
    onSizeRequestHandled: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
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
                navController.startAgainAt(homeRoute(key.kind))
            }
        },
        childAvatar = {
            ChildSwitcher(
                profiles = home.profiles,
                current = home.current,
                onSelect = viewModel::select,
                onAddChild = { navController.navigate(ChildFormRoute()) { launchSingleTop = true } },
                onManageChildren = { navController.navigate(ManageChildrenRoute) { launchSingleTop = true } },
                onAddPregnancy = { navController.navigate(PregnancyFormRoute()) { launchSingleTop = true } },
            )
        },
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    LaunchedEffect(backStackEntry?.id, home) {
        val target = backStackEntry?.let { redirectFrom(it, home) }
        if (target != null) navController.startAgainAt(target)
    }
    LaunchedEffect(photoRequest, destination == null) {
        if (photoRequest != null && destination != null) {
            onPhotoRequestHandled()
            if (home.profiles.any { it.key == ProfileKey(ProfileKind.CHILD, photoRequest) }) {
                // Also on top of another photo form, which keeps what is in it.
                navController.navigate(ChildPhotoFormRoute(photoRequest))
            }
        }
    }
    // The size on which the wardrobe is being opened, until it is shown.
    var sizeToShow by remember { mutableStateOf<SizeRequest?>(null) }
    LaunchedEffect(sizeRequest, destination == null) {
        if (sizeRequest != null && destination != null) {
            onSizeRequestHandled()
            val key = ProfileKey(ProfileKind.CHILD, sizeRequest.childId)
            if (home.profiles.any { it.key == key }) {
                // Not in this effect, which ends now that the request is handled.
                scope.launch {
                    viewModel.open(key)
                    if (navController.currentDestination?.isHome() == true) {
                        navController.startAgainAt(WardrobeRoute)
                    } else {
                        navController.navigate(WardrobeRoute)
                    }
                    sizeToShow = sizeRequest
                }
            }
        }
    }
    LaunchedEffect(sizeToShow, backStackEntry?.id) {
        sizeToShow?.let { navController.showSizeInWardrobe(it) }
        sizeToShow = null
    }
    BirthReminder(
        isAtHome = destination?.isHome() == true,
        isForSomethingElse = photoRequest != null || sizeRequest != null,
        onEnter = { pregnancyId -> navController.navigate(BirthRoute(pregnancyId)) { launchSingleTop = true } },
    )
}

/** One of the screens where the app is at home, where nothing is being typed. */
private fun NavDestination.isHome(): Boolean =
    hasRoute<ProfileSelectionRoute>() || hasRoute<PregnancyRoute>() ||
        TopLevelDestination.entries.any { hasRoute(it.route::class) }

/** The first screen. With several profiles the parents choose, also if one was current before. */
internal fun startRoute(home: ProfilesState): Any = when (home.profiles.size) {
    0 -> WelcomeRoute
    1 -> homeRoute(home.profiles.single().key.kind)
    else -> ProfileSelectionRoute
}

/** The wardrobe, growth and milestones belong to a child; a pregnancy has one page (B11). */
private fun homeRoute(kind: ProfileKind): Any = when (kind) {
    ProfileKind.CHILD -> WardrobeRoute
    ProfileKind.PREGNANCY -> PregnancyRoute
}

/** Where to go if the screen no longer fits the profiles; null if it does. */
private fun redirectFrom(entry: NavBackStackEntry, home: ProfilesState): Any? {
    val destination = entry.destination
    val shownChild = when {
        destination.hasRoute<ClothingSizesRoute>() -> entry.toRoute<ClothingSizesRoute>().childId
        destination.hasRoute<ChildPhotosRoute>() -> entry.toRoute<ChildPhotosRoute>().childId
        else -> null
    }
    if (shownChild != null && home.profiles.none { it.key == ProfileKey(ProfileKind.CHILD, shownChild) }) {
        val current = home.current ?: return startRoute(home)
        return homeRoute(current.key.kind)
    }
    val onWelcome = destination.hasRoute<WelcomeRoute>()
    val onSelection = destination.hasRoute<ProfileSelectionRoute>()
    val onMainSection = TopLevelDestination.entries.any { destination.hasRoute(it.route::class) }
    val onPregnancy = destination.hasRoute<PregnancyRoute>()
    if (home.profiles.isEmpty()) return WelcomeRoute.takeIf { onSelection || onMainSection || onPregnancy }
    // On the welcome screen if the first profile has arrived, by a sync or by restoring an archived one.
    return when (home.current?.key?.kind) {
        null -> ProfileSelectionRoute.takeIf { onWelcome || onMainSection || onPregnancy }
        ProfileKind.CHILD -> WardrobeRoute.takeIf { onWelcome || onPregnancy }
        ProfileKind.PREGNANCY -> PregnancyRoute.takeIf { onWelcome || onMainSection }
    }
}

/**
 * Chooses a size in the wardrobe that has just been opened, as a tap on the size does. Waits until the
 * wardrobe is there, which opens on the size in use now. Does nothing on another screen.
 */
private suspend fun NavController.showSizeInWardrobe(request: SizeRequest) {
    val wardrobe = currentBackStackEntry?.takeIf { it.destination.hasRoute<WardrobeRoute>() } ?: return
    // The one that ClothingView uses, with the same key.
    val clothing = ViewModelProvider(wardrobe, ClothingViewModel.factory(request.childId))
        .get("clothing-${request.childId}", ClothingViewModel::class.java)
    val sizes = clothing.state.filterNotNull().first().overview.sizes
    sizes.firstOrNull { it.slot.key == request.sizeKey }?.let { clothing.selectSize(it.slot) }
}

/** Shows [route] as if the app had just started there: back leaves the app. */
private fun NavController.startAgainAt(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
