package io.github.kebasaa.littlewardrobes.ui.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.backup.export.ExportSection
import io.github.kebasaa.littlewardrobes.ui.backup.restore.ImportSection
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold

/**
 * The "Backup & export" screen (work_plan.md B9): one section per package. A phone with viewing only exports, but
 * imports nothing.
 */
@Composable
fun BackupScreen(onReview: () -> Unit, onBack: () -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.menu_backup), onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ExportSection()
            if (LocalCanChange.current) ImportSection(onReview)
        }
    }
}
