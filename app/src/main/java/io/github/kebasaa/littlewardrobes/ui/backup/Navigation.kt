package io.github.kebasaa.littlewardrobes.ui.backup

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.backup.restore.ImportScreen
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.navigation.BackupRoute
import io.github.kebasaa.littlewardrobes.ui.sync.SyncConflictsRoute
import kotlinx.serialization.Serializable

/** Only the import, for a new phone that has nothing to export yet. Opened from the welcome screen. */
@Serializable
data object ImportRoute

/** "Backup & export" in the overflow menu. */
fun NavGraphBuilder.backupGraph(navController: NavController) {
    val review: () -> Unit = { navController.navigate(SyncConflictsRoute) { launchSingleTop = true } }

    composable<BackupRoute> {
        BackupScreen(onReview = review, onBack = { navController.navigateUp() })
    }
    composable<ImportRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ImportScreen(onReview = review, onBack = { navController.navigateUp() })
        }
    }
}
