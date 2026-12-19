package io.github.kebasaa.littlewardrobes.ui.backup

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.kebasaa.littlewardrobes.ui.navigation.BackupRoute

/** "Backup & export" in the overflow menu. */
fun NavGraphBuilder.backupGraph(navController: NavController) {
    composable<BackupRoute> {
        BackupScreen(onBack = { navController.navigateUp() })
    }
}
