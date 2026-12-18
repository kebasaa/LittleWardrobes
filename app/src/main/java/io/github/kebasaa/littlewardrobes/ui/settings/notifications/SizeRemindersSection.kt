package io.github.kebasaa.littlewardrobes.ui.settings.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderStore
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.NotificationsOffHint
import io.github.kebasaa.littlewardrobes.ui.common.rememberNotificationAccess
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader

/**
 * Settings > Size reminders (PRED-05): on or off for each child, and how early while any is on. Off until the
 * parents turn one on; only then is Android asked for the permission to notify, and without it the
 * reminder stays off. Not there without a child.
 */
@Composable
fun SizeRemindersSection(
    viewModel: SizeRemindersViewModel = viewModel(factory = SizeRemindersViewModel.Factory),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    // Also after the question of Android, during which the activity can be created again.
    var childToTurnOn by rememberSaveable { mutableStateOf<String?>(null) }
    val access = rememberNotificationAccess(
        channelId = NotificationChannels.SIZE_REMINDERS,
        onGranted = { childToTurnOn?.let { viewModel.setOn(it, true) } },
    )
    val state = current ?: return
    if (state.children.isEmpty()) return

    Column(Modifier.fillMaxWidth()) {
        SettingsSectionHeader(R.string.size_reminders_title)
        Text(
            text = stringResource(R.string.size_reminders_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        state.children.forEach { child ->
            ChildRow(
                profile = child.profile,
                isOn = child.isOn,
                onChange = { isOn ->
                    if (isOn) {
                        childToTurnOn = child.profile.child.id
                        access.request()
                    } else {
                        viewModel.setOn(child.profile.child.id, false)
                    }
                },
            )
        }
        if (!access.canNotify && (access.wasRefused || state.isAnyOn)) NotificationsOffHint()
        if (state.isAnyOn) WarningWeeksRow(state.warningWeeks, viewModel::changeWarningWeeks)
    }
}

/** The whole row is the switch. */
@Composable
private fun ChildRow(profile: ChildProfile, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ChildAvatar(profile.picture, profile.gender)
        Spacer(Modifier.width(16.dp))
        Text(
            text = childLabel(profile),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(16.dp))
        // The row handles the click; the switch only shows the state.
        Switch(checked = isOn, onCheckedChange = null)
    }
}

/** For all children. The number is in the text, which wraps with large letters, not between the buttons. */
@Composable
private fun WarningWeeksRow(weeks: Int, onChange: (by: Int) -> Unit) {
    val colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.size_reminders_weeks_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pluralStringResource(R.plurals.size_reminders_weeks, weeks, weeks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // An IconButton takes 48 dp, although its circle is smaller.
        IconButton(
            onClick = { onChange(-WEEKS_STEP) },
            enabled = weeks > SizeReminderStore.MIN_WARNING_WEEKS,
            colors = colors,
        ) {
            Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.size_reminders_weeks_less))
        }
        IconButton(
            onClick = { onChange(WEEKS_STEP) },
            enabled = weeks < SizeReminderStore.MAX_WARNING_WEEKS,
            colors = colors,
        ) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.size_reminders_weeks_more))
        }
    }
}

/** A single week makes no difference to an estimate. */
private const val WEEKS_STEP = 2
