package io.github.kebasaa.littlewardrobes.ui.backup.restore

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportState
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader

/** Some apps behind the file picker do not know ZIP files and call them just data. */
private val ZipTypes = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/**
 * Backup & export > Import (DATA-06): choosing a file, what is in it and what would happen, and how it went.
 *
 * @param onReview opens the page with the values that were changed in two places.
 * @param onFinished called when the user has read that an import has succeeded.
 */
@Composable
internal fun ImportSection(
    onReview: () -> Unit,
    onFinished: () -> Unit = {},
    viewModel: ImportViewModel = viewModel(factory = ImportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var noApp by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.OpenDocument() },
        onResult = { uri -> if (uri != null) viewModel.open(context, uri) },
    )

    Column(Modifier.fillMaxWidth()) {
        when (val current = state) {
            is ImportState.Running -> ImportRunning(current.progress, onCancel = viewModel::cancel)
            is ImportState.Ready -> ImportSummaryCard(
                summary = current.summary,
                onImport = viewModel::start,
                onCancel = viewModel::dismiss,
            )
            else -> {
                ImportResult(
                    state = current,
                    onReview = onReview,
                    onClose = {
                        viewModel.dismiss()
                        if (current is ImportState.Done) onFinished()
                    },
                )
                SettingsSectionHeader(R.string.backup_import_title)
                Paragraph(stringResource(R.string.backup_import_text))
                Paragraph(stringResource(R.string.backup_import_newer_stays))
                Button(
                    onClick = {
                        noApp = try {
                            filePicker.launch(ZipTypes)
                            false
                        } catch (_: ActivityNotFoundException) {
                            true
                        }
                    },
                    modifier = Modifier.padding(16.dp).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.backup_import_choose))
                }
                if (noApp) {
                    Text(
                        text = stringResource(R.string.backup_import_no_app),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
}
