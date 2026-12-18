package io.github.kebasaa.littlewardrobes.ui.settings.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow

/** Settings > Google backup: off until the user turns it on (work_plan.md DATA-07). */
@Composable
fun GoogleBackupSection(
    viewModel: GoogleBackupViewModel = viewModel(factory = GoogleBackupViewModel.Factory),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionHeader(R.string.google_backup_title)
        SettingsSwitchRow(
            title = R.string.google_backup_switch,
            summary = R.string.google_backup_summary,
            checked = enabled,
            onCheckedChange = viewModel::setEnabled,
        )
    }
}
