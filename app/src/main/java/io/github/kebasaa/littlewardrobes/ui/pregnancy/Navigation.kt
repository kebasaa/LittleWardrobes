package io.github.kebasaa.littlewardrobes.ui.pregnancy

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.ui.children.ChildFormRoute
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.children.ManageChildrenRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.common.ChildSwitcher
import io.github.kebasaa.littlewardrobes.ui.common.RemovalKind
import io.github.kebasaa.littlewardrobes.ui.common.removalFrom
import io.github.kebasaa.littlewardrobes.ui.common.returnWithRemoval
import io.github.kebasaa.littlewardrobes.ui.navigation.HouseholdRoute
import io.github.kebasaa.littlewardrobes.ui.navigation.OverflowMenu
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthCard
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.birthGraph
import io.github.kebasaa.littlewardrobes.ui.pregnancy.close.ClosePregnancyScreen
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.EntryFormScreen
import io.github.kebasaa.littlewardrobes.ui.pregnancy.form.PregnancyFormScreen
import io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe.ClosedWardrobeEntry
import io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe.WardrobeCard
import io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe.babyWardrobeGraph
import io.github.kebasaa.littlewardrobes.ui.settings.pregnancies.PregnancyRecordsScreen
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncIndicator
import kotlinx.serialization.Serializable

/** The page of the current profile, if that is a pregnancy: where the app is at home then (B11). */
@Serializable
data object PregnancyRoute

/** The page of any pregnancy, with a back arrow: a closed one, or the one before a child's birth. */
@Serializable
data class PregnancyRecordRoute(val pregnancyId: String)

/** Adds a pregnancy, or edits [pregnancyId]. */
@Serializable
data class PregnancyFormRoute(val pregnancyId: String? = null)

/** Closes the record of a pregnancy without a birth. */
@Serializable
data class ClosePregnancyRoute(val pregnancyId: String)

/**
 * Adds an entry to a pregnancy, or opens [entryId]. A screen that leads here with an ID has to offer
 * the undo of a removal, see `removalFrom`.
 */
@Serializable
data class PregnancyEntryRoute(val pregnancyId: String, val entryId: String? = null)

/** The closed and earlier pregnancies, from Settings. */
@Serializable
data object PregnancyRecordsRoute

/**
 * The pregnancies; one line in ui/navigation/AppNavHost.kt. [onOpenProfile] makes a profile the
 * current one and shows it, [onRemoveProfile] asks whether to delete the current one.
 */
fun NavGraphBuilder.pregnancyGraph(
    navController: NavController,
    homeViewModel: HomeViewModel,
    onOpenProfile: (ProfileKey) -> Unit,
    onRemoveProfile: () -> Unit,
) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<PregnancyRoute> { entry ->
        val home by homeViewModel.state.collectAsStateWithLifecycle()
        // Null for the moment in which another profile has been chosen: ui/children/AppHome.kt leaves
        // this page then.
        val profile = home?.current as? PregnancyProfile
        if (profile != null) {
            // Another pregnancy starts at the top again.
            key(profile.pregnancy.id) {
                PregnancyScreen(
                    pregnancyId = profile.pregnancy.id,
                    removal = removalFrom(entry, RemovalKind.PREGNANCY_ENTRY),
                    onOpen = open,
                    navigationIcon = {
                        ChildSwitcher(
                            profiles = home?.profiles.orEmpty(),
                            current = profile,
                            onSelect = homeViewModel::select,
                            onAddChild = { open(ChildFormRoute()) },
                            onManageChildren = { open(ManageChildrenRoute) },
                            onAddPregnancy = { open(PregnancyFormRoute()) },
                        )
                    },
                    actions = {
                        SyncIndicator(onClick = { open(HouseholdRoute) })
                        OverflowMenu(onSelect = { open(it.route) }, onRemoveProfile = onRemoveProfile)
                    },
                    cards = {
                        WardrobeCard(it.pregnancy.id, onOpen = open)
                        BirthCard(it, onOpen = open)
                    },
                )
            }
        }
    }
    composable<PregnancyRecordRoute> { entry ->
        PregnancyScreen(
            pregnancyId = entry.toRoute<PregnancyRecordRoute>().pregnancyId,
            removal = removalFrom(entry, RemovalKind.PREGNANCY_ENTRY),
            onOpen = open,
            navigationIcon = { BackArrow(onBack = { navController.navigateUp() }) },
            // Also here, for a record that has just been reopened.
            cards = {
                WardrobeCard(it.pregnancy.id, onOpen = open)
                BirthCard(it, onOpen = open)
            },
            end = { ClosedWardrobeEntry(it, onOpen = open) },
        )
    }
    composable<PregnancyFormRoute> { entry ->
        val pregnancyId = entry.toRoute<PregnancyFormRoute>().pregnancyId
        ChangeScreen(onBack = { navController.navigateUp() }) {
            PregnancyFormScreen(
                onBack = { navController.navigateUp() },
                onCreated = { id -> onOpenProfile(ProfileKey(ProfileKind.PREGNANCY, id)) },
                onClose = { if (pregnancyId != null) open(ClosePregnancyRoute(pregnancyId)) },
                onEnterBirth = { if (pregnancyId != null) open(BirthRoute(pregnancyId)) },
            )
        }
    }
    composable<ClosePregnancyRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ClosePregnancyScreen(
                onBack = { navController.navigateUp() },
                // Back to the page of the pregnancy. If it was the current profile, the app goes on to
                // another one from there.
                onClosed = { navController.popBackStack<PregnancyFormRoute>(inclusive = true) },
            )
        }
    }
    composable<PregnancyEntryRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            EntryFormScreen(
                onBack = { navController.navigateUp() },
                onRemoved = { navController.returnWithRemoval(RemovalKind.PREGNANCY_ENTRY, it) },
            )
        }
    }
    composable<PregnancyRecordsRoute> {
        PregnancyRecordsScreen(
            onBack = { navController.navigateUp() },
            onOpen = { pregnancyId -> open(PregnancyRecordRoute(pregnancyId)) },
        )
    }
    babyWardrobeGraph(navController)
    birthGraph(navController, onOpenProfile)
}

@Composable
private fun BackArrow(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.navigate_back))
    }
}
