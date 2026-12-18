package io.github.kebasaa.littlewardrobes.ui.common

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.notifications.areNotificationsOn
import io.github.kebasaa.littlewardrobes.notifications.canNotify

/**
 * Whether a screen may turn a reminder on.
 *
 * @property canNotify Android shows the notifications.
 * @property wasRefused they were asked for here, and Android does not show them.
 * @property request call it when a reminder is turned on: asks Android for the permission if needed.
 */
class NotificationAccess(val canNotify: Boolean, val wasRefused: Boolean, val request: () -> Unit)

/**
 * The permission to notify (Android 13+), asked for only when a reminder is turned on (work_plan.md B1). If
 * it is refused, show [NotificationsOffHint].
 *
 * @param channelId one of `NotificationChannels`, which the parents can also turn off on its own.
 * @param onGranted turns the reminder on. Called at once if nothing has to be asked.
 */
@Composable
fun rememberNotificationAccess(channelId: String, onGranted: () -> Unit): NotificationAccess {
    val context = LocalContext.current
    // Read again after a visit to the settings of the phone.
    var canNotify by remember { mutableStateOf(context.canNotify(channelId)) }
    LifecycleResumeEffect(Unit) {
        canNotify = context.canNotify(channelId)
        onPauseOrDispose {}
    }
    var wasRefused by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.RequestPermission() },
        onResult = { isGranted ->
            wasRefused = !isGranted
            if (isGranted) onGranted()
        },
    )
    return NotificationAccess(canNotify, wasRefused) {
        if (context.canNotify(channelId)) {
            onGranted()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.areNotificationsOn()) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            wasRefused = true
        }
    }
}

/** Why there can be no reminder, with the way to change it. */
@Composable
fun NotificationsOffHint() {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.photos_reminder_refused),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    TextButton(
        onClick = { context.openNotificationSettings() },
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.photos_reminder_settings))
    }
}

private fun Context.openNotificationSettings() {
    val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    try {
        startActivity(settings)
    } catch (_: ActivityNotFoundException) {
        // A phone without this screen: the text above says what to look for.
    }
}
