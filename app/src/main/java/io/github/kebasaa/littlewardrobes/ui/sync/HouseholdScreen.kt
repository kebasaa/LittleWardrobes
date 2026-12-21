package io.github.kebasaa.littlewardrobes.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.ui.common.ActionMenu
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncStatusSection
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * "Household sync" in the overflow menu: this phone, the phones it is paired with, and pairing another one
 * (SYNC-04, SYNC-06), and how the sync with each one stands, with "Sync now" and what there is to review (SYNC-13).
 */
@Composable
fun HouseholdScreen(
    onBack: () -> Unit,
    onInvite: () -> Unit,
    onJoin: () -> Unit,
    onReview: () -> Unit,
    viewModel: HouseholdViewModel = viewModel(factory = HouseholdViewModel.Factory),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.menu_household), onBack = onBack) { padding ->
        val shown = ui
        if (shown == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Household(shown, viewModel, onInvite, onJoin, onReview, Modifier.padding(padding))
        }
    }
}

@Composable
private fun Household(
    shown: HouseholdUi,
    viewModel: HouseholdViewModel,
    onInvite: () -> Unit,
    onJoin: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier,
) {
    // What is being renamed: an ID, THIS_PHONE, or null.
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        Paragraph(stringResource(R.string.sync_household_intro))

        SectionTitle(stringResource(R.string.sync_this_phone_title))
        Text(
            text = shown.thisPhone,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (shown.thisRole == DeviceRole.VIEWER) Paragraph(stringResource(R.string.sync_role_this_phone_viewer))
        if (shown.others.isEmpty()) {
            Text(
                text = stringResource(R.string.sync_this_phone_not_paired),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        TextButton(
            onClick = { renaming = THIS_PHONE },
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.sync_rename_this_phone))
        }
        shown.replaced?.let { Paragraph(stringResource(R.string.sync_restored_notice, it.name)) }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle(stringResource(R.string.sync_paired_title))
        if (shown.others.isEmpty()) {
            Paragraph(stringResource(R.string.sync_paired_none))
        }
        shown.others.forEach { device ->
            DeviceRow(
                device = device,
                onRename = { renaming = device.id },
                onRemove = { removing = device.id },
                onRole = { role -> viewModel.setRole(device.id, role) },
            )
        }
        SyncStatusSection(onReview = onReview)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A phone with viewing only cannot invite (SYNC-15).
            if (LocalCanChange.current) {
                Button(onClick = onInvite, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sync_invite_button))
                }
            }
            OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sync_join_button))
            }
        }
    }

    val renamed = renaming
    val current = when (renamed) {
        null -> null
        THIS_PHONE -> shown.thisPhone
        else -> shown.others.find { it.id == renamed }?.name
    }
    if (renamed != null && current != null) {
        RenameDialog(
            current = current,
            onSave = { name ->
                if (renamed == THIS_PHONE) viewModel.renameThisPhone(name) else viewModel.rename(renamed, name)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
    val removed = removing?.let { id -> shown.others.find { it.id == id } }
    if (removed != null) {
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.sync_remove_title, removed.name)) },
            text = { Text(stringResource(R.string.sync_remove_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.remove(removed.id)
                        removing = null
                    },
                ) {
                    Text(stringResource(R.string.sync_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(stringResource(R.string.sync_cancel)) }
            },
        )
    }
}

@Composable
private fun DeviceRow(
    device: PairedDevice,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    onRole: (DeviceRole) -> Unit,
) {
    val since = device.pairedAt.atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Name and date are read out together.
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
        ) {
            Text(device.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.sync_paired_since, since),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (device.role == DeviceRole.VIEWER) {
                Text(
                    text = stringResource(R.string.sync_role_viewer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // On a phone with viewing only, the menu is not shown at all (ActionMenu).
        val roleAction = if (device.role == DeviceRole.VIEWER) {
            MenuAction(R.string.sync_role_give_full) { onRole(DeviceRole.FULL) }
        } else {
            MenuAction(R.string.sync_role_make_viewer) { onRole(DeviceRole.VIEWER) }
        }
        ActionMenu(
            actions = listOf(
                MenuAction(R.string.sync_rename, onRename),
                roleAction,
                MenuAction(R.string.sync_remove, onRemove),
            ),
            contentDescription = stringResource(R.string.sync_device_menu, device.name),
        )
    }
}

/** A dialog with the name of a phone, ready to type in. */
@Composable
private fun RenameDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(current, selection = TextRange(0, current.length)))
    }
    val canSave = PeerRepository.cleanName(value.text) != null
    val save = { if (canSave) onSave(value.text) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Not the width of the platform: with it, a text field in a dialog never comes to rest in the tests
        // (robolectric/robolectric#8460).
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 24.dp),
        title = { Text(stringResource(R.string.sync_rename_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(stringResource(R.string.sync_rename_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = save, enabled = canSave) { Text(stringResource(R.string.sync_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sync_cancel)) }
        },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** In place of an ID: this phone. Not a fingerprint, so no device has it. */
private const val THIS_PHONE = "this-phone"
