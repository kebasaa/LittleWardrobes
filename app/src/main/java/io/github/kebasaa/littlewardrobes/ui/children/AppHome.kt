package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.kebasaa.littlewardrobes.ui.children.remove.RemoveProfile
import io.github.kebasaa.littlewardrobes.ui.common.ChildSwitcher
import io.github.kebasaa.littlewardrobes.ui.growth.ClothingSizesRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.ClothingViewModel
import io.github.kebasaa.littlewardrobes.ui.inventory.StillNeededRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoeSizesRoute
import io.github.kebasaa.littlewardrobes.ui.navigation.AppShell
import io.github.kebasaa.littlewardrobes.ui.navigation.TopLevelDestination
import io.github.kebasaa.littlewardrobes.ui.navigation.WardrobeRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyFormRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRecordRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthReminder
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe.BabyWardrobeRoute
import io.github.kebasaa.littlewardrobes.ui.sync.SyncConflictsRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotoFormRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotosRoute
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The app from its start (NAV-01, NAV-02): the list of the children and pregnancies, also if there is
 * only one, or the welcome screen without any. Until the database has been read, only the window's
 * background is shown.
 *
 * A profile opens on top of the list, so that back leads to the others.
 *
 * If the current profile changes while the app runs (another one chosen in the switcher, a child
 * archived or deleted, a pregnancy closed, something removed by a sync), the main sections give way to
 * whichever screen is right then. So do the screens that only show what was
 * recorded for a child that is no longer a profile. A form stays until it is left: something may be typed in.
 *
 * "Remove child" in the menu of the main sections asks with [RemoveProfile] about the current profile, and
 * then leads to the list of those that are left.
 *
 * Around the due date, [BirthReminder] asks on top of these screens whether to enter the birth.
 *
 * @param photoRequest the ID of a child whose photo reminder was tapped: its empty photo form opens on
 *   top, as soon as there are screens. Not if the child was archived or removed since.
 * @param sizeRequest the size of a size reminder that was tapped: the wardrobe of its child opens on it,
 *   under the same conditions. A form that is open stays below it.
 * @param reviewRequest the notification after a sync was tapped: what there is to review opens on top.
 */
@Composable
fun AppHome(
    photoRequest: String? = null,
    onPhotoRequestHandled: () -> Unit = {},
    sizeRequest: SizeRequest? = null,
    onSizeRequestHandled: () -> Unit = {},
    reviewRequest: Boolean = false,
    onReviewRequestHandled: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val home = state ?: return

    val navController = rememberNavController()
    val startDestination = remember { startRoute(home) }
    val scope = rememberCoroutineScope()
    // The ID of the profile that the parents are asked about.
    var toRemove by rememberSaveable { mutableStateOf<String?>(null) }

    AppShell(
        navController = navController,
        startDestination = startDestination,
        homeViewModel = viewModel,
        onOpenProfile = { key ->
            scope.launch {
                viewModel.open(key)
                navController.openOnList(homeRoute(key.kind))
            }
        },
        // Read only when it is needed: with [home] in this lambda, every change would rebuild the graph.
        onRemoveProfile = { toRemove = viewModel.state.value?.current?.key?.id },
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
        val target = backStackEntry?.let { redirectFrom(it, navController.previousBackStackEntry?.destination, home) }
        when (target) {
            null -> {}
            WelcomeRoute, ProfileSelectionRoute -> navController.startAgainAt(target)
            else -> navController.openOnList(target)
        }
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
    LaunchedEffect(reviewRequest, destination == null) {
        if (reviewRequest && destination != null) {
            onReviewRequestHandled()
            navController.navigate(SyncConflictsRoute) { launchSingleTop = true }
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
                        navController.openOnList(WardrobeRoute)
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
    val profileToRemove = home.profiles.firstOrNull { it.key.id == toRemove }
    if (profileToRemove != null) {
        RemoveProfile(
            profile = profileToRemove,
            onRemove = {
                toRemove = null
                // Without any other profile, the welcome screen follows once this one is gone.
                navController.returnToList()
            },
            onCancel = { toRemove = null },
        )
    }
    BirthReminder(
        isAtHome = destination?.isHome() == true,
        isForSomethingElse = photoRequest != null || sizeRequest != null || reviewRequest,
        onEnter = { pregnancyId -> navController.navigate(BirthRoute(pregnancyId)) { launchSingleTop = true } },
    )
}

/** One of the screens where the app is at home, where nothing is being typed. */
private fun NavDestination.isHome(): Boolean =
    hasRoute<ProfileSelectionRoute>() || isTabOfChild() || isTabOfPregnancy()

private fun NavDestination.isTabOfChild(): Boolean =
    TopLevelDestination.entries.any { hasRoute(it.route::class) }

private fun NavDestination.isTabOfPregnancy(): Boolean =
    TopLevelDestination.entries.any { hasRoute(it.pregnancyRoute::class) }

/** The first screen: the list, also with one profile, and whichever was current before. */
internal fun startRoute(home: ProfilesState): Any =
    if (home.profiles.isEmpty()) WelcomeRoute else ProfileSelectionRoute

/** Where a profile opens: a child on its wardrobe, a pregnancy on its page, which is its timeline (B11). */
private fun homeRoute(kind: ProfileKind): Any = when (kind) {
    ProfileKind.CHILD -> WardrobeRoute
    ProfileKind.PREGNANCY -> PregnancyRoute
}

/** A page of a pregnancy, or of a baby that is not born, from which the screens of its wardrobe open. */
private fun NavDestination.isOfPregnancy(): Boolean =
    isTabOfPregnancy() || hasRoute<PregnancyRecordRoute>() || hasRoute<BabyWardrobeRoute>()

/**
 * Where to go if the screen no longer fits the profiles; null if it does.
 *
 * @param previous the screen below this one.
 */
private fun redirectFrom(entry: NavBackStackEntry, previous: NavDestination?, home: ProfilesState): Any? {
    val destination = entry.destination
    val shownChild = when {
        destination.hasRoute<ClothingSizesRoute>() -> entry.toRoute<ClothingSizesRoute>().childId
        destination.hasRoute<ChildPhotosRoute>() -> entry.toRoute<ChildPhotosRoute>().childId
        destination.hasRoute<ShoeSizesRoute>() -> entry.toRoute<ShoeSizesRoute>().childId
        destination.hasRoute<StillNeededRoute>() -> entry.toRoute<StillNeededRoute>().childId
        else -> null
    }
    // A baby that is not born is no profile: its wardrobe goes with the page of its pregnancy.
    if (shownChild != null && previous?.isOfPregnancy() != true &&
        home.profiles.none { it.key == ProfileKey(ProfileKind.CHILD, shownChild) }
    ) {
        val current = home.current ?: return startRoute(home)
        return homeRoute(current.key.kind)
    }
    val onWelcome = destination.hasRoute<WelcomeRoute>()
    val onSelection = destination.hasRoute<ProfileSelectionRoute>()
    val onChild = destination.isTabOfChild()
    val onPregnancy = destination.isTabOfPregnancy()
    if (home.profiles.isEmpty()) return WelcomeRoute.takeIf { onSelection || onChild || onPregnancy }
    // The first profile has arrived, by a sync or by restoring an archived one.
    if (onWelcome) return ProfileSelectionRoute
    return when (home.current?.key?.kind) {
        null -> ProfileSelectionRoute.takeIf { onChild || onPregnancy }
        ProfileKind.CHILD -> WardrobeRoute.takeIf { onPregnancy }
        ProfileKind.PREGNANCY -> PregnancyRoute.takeIf { onChild }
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

/** Shows [route], where a profile is at home, with only the list of the profiles below it. */
private fun NavController.openOnList(route: Any) {
    returnToList()
    navigate(route) { launchSingleTop = true }
}

private fun NavController.returnToList() {
    val isOnList = currentDestination?.hasRoute<ProfileSelectionRoute>() == true
    // Not there after the welcome screen.
    if (!isOnList && !popBackStack<ProfileSelectionRoute>(inclusive = false)) startAgainAt(ProfileSelectionRoute)
}

/** Shows [route] as if the app had just started there: back leaves the app. */
private fun NavController.startAgainAt(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
