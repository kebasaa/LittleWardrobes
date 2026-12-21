package io.github.kebasaa.littlewardrobes.ui.sync

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.navigation.BackupRoute
import io.github.kebasaa.littlewardrobes.ui.navigation.HouseholdRoute
import io.github.kebasaa.littlewardrobes.ui.sync.conflicts.ConflictsScreen
import io.github.kebasaa.littlewardrobes.ui.sync.pairing.InviteScreen
import io.github.kebasaa.littlewardrobes.ui.sync.pairing.JoinScreen
import kotlinx.serialization.Serializable

/** Showing a pairing code. */
@Serializable
data object InviteRoute

/** Scanning the pairing code of another phone. */
@Serializable
data object JoinRoute

/** What to review after syncing: conflicts and profiles deleted on another phone. */
@Serializable
data object SyncConflictsRoute

/** "Household sync" in the overflow menu, pairing, and what to review after syncing. */
fun NavGraphBuilder.householdGraph(navController: NavController) {
    composable<HouseholdRoute> {
        HouseholdScreen(
            onBack = { navController.navigateUp() },
            onInvite = { navController.navigate(InviteRoute) },
            onJoin = { navController.navigate(JoinRoute) },
            onReview = { navController.navigate(SyncConflictsRoute) { launchSingleTop = true } },
        )
    }
    composable<InviteRoute> {
        InviteScreen(onBack = { navController.navigateUp() })
    }
    composable<JoinRoute> {
        JoinScreen(onBack = { navController.navigateUp() }, onExport = { navController.navigate(BackupRoute) })
    }
    composable<SyncConflictsRoute> {
        ConflictsScreen(onBack = { navController.navigateUp() })
    }
}
