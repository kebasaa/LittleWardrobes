package io.github.kebasaa.littlewardrobes.ui.backup.export

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportState
import io.github.kebasaa.littlewardrobes.data.backup.export.exportFileName
import io.github.kebasaa.littlewardrobes.ui.children.profileDetail
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow
import java.time.LocalDate
import kotlinx.serialization.json.Json

private const val ZIP = "application/zip"

/**
 * Backup & export > Export (DATA-03 to DATA-05): what to export, where to, and how it went. While an export is
 * running, there is only its progress.
 */
@Composable
internal fun ExportSection(viewModel: ExportViewModel = viewModel(factory = ExportViewModel.Factory)) {
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // All saved, because Android may end the app while its file picker is open.
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    var withPregnancy by rememberSaveable { mutableStateOf(false) }
    // The scope for which the user is choosing a place, as JSON.
    var pendingScope by rememberSaveable { mutableStateOf<String?>(null) }
    var noApp by remember { mutableStateOf(false) }

    val placePicker = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.CreateDocument(ZIP) },
        onResult = { uri ->
            val scope = pendingScope
            pendingScope = null
            if (uri != null && scope != null) viewModel.start(Json.decodeFromString<ExportScope>(scope), context, uri)
        },
    )
    // The household, also if the chosen profile is not there any more.
    val chosen = choices.firstOrNull { it.id == chosenId }

    fun choosePlace() {
        val today = LocalDate.now()
        pendingScope = Json.encodeToString(chosen?.scope(withPregnancy) ?: ExportScope.Household)
        noApp = try {
            placePicker.launch(
                chosen?.fileName(today) ?: exportFileName(ExportScope.Kind.HOUSEHOLD, name = "", date = today),
            )
            false
        } catch (_: ActivityNotFoundException) {
            pendingScope = null
            true
        }
    }

    Column(Modifier.fillMaxWidth()) {
        when (val current = state) {
            is ExportState.Running -> ExportRunning(current.progress, onCancel = viewModel::cancel)
            else -> {
                ExportResult(current, onClose = viewModel::dismiss)
                SettingsSectionHeader(R.string.backup_export_title)
                Paragraph(stringResource(R.string.backup_export_text))
                Paragraph(stringResource(R.string.backup_export_removed))
                NotEncryptedCard()
                ScopeChoice(choices, chosen, onChoose = { chosenId = it })
                if (chosen?.hasPregnancy == true) {
                    SettingsSwitchRow(
                        title = R.string.backup_with_pregnancy,
                        summary = R.string.backup_with_pregnancy_detail,
                        checked = withPregnancy,
                        onCheckedChange = { withPregnancy = it },
                    )
                }
                Button(
                    onClick = { choosePlace() },
                    // Else a second tap would open a second picker, and leave an empty file.
                    enabled = pendingScope == null,
                    modifier = Modifier.padding(16.dp).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.backup_export_button))
                }
                if (noApp) {
                    Text(
                        text = stringResource(R.string.backup_no_app),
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

@Composable
private fun NotEncryptedCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.backup_not_encrypted_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.backup_not_encrypted), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** @param onChoose gets the ID of the profile, null for the household. */
@Composable
private fun ScopeChoice(choices: List<ExportChoice>, chosen: ExportChoice?, onChoose: (String?) -> Unit) {
    Text(
        text = stringResource(R.string.backup_scope_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
    Column(Modifier.selectableGroup()) {
        ScopeRow(
            title = stringResource(R.string.backup_scope_household),
            detail = stringResource(R.string.backup_scope_household_detail),
            isChosen = chosen == null,
            onChoose = { onChoose(null) },
        )
        choices.forEach { choice ->
            ScopeRow(
                title = profileLabel(choice.profile),
                detail = if (choice.isArchived) {
                    stringResource(R.string.backup_scope_archived)
                } else {
                    profileDetail(choice.profile)
                },
                isChosen = choice.id == chosen?.id,
                onChoose = { onChoose(choice.id) },
            )
        }
    }
}

@Composable
private fun ScopeRow(title: String, detail: String?, isChosen: Boolean, onChoose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = isChosen, role = Role.RadioButton, onClick = onChoose)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // The row handles the click; the button only shows the state.
        RadioButton(selected = isChosen, onClick = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
