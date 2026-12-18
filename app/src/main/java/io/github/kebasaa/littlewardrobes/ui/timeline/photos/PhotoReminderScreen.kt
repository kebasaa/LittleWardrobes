package io.github.kebasaa.littlewardrobes.ui.timeline.photos

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PhotoInterval
import io.github.kebasaa.littlewardrobes.data.repo.PhotoReminderRepository
import io.github.kebasaa.littlewardrobes.data.repo.PhotoReminderState
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.milestones.record.ChoiceRow
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow
import io.github.kebasaa.littlewardrobes.ui.timeline.events.ChildHint
import io.github.kebasaa.littlewardrobes.ui.timeline.events.ChildHintText
import io.github.kebasaa.littlewardrobes.ui.timeline.events.childHint
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class PhotoReminderViewModel(
    private val childId: String,
    children: ChildRepository,
    private val reminders: PhotoReminderRepository,
    /** Plans the next look at the reminders, or stops looking. */
    private val onChanged: () -> Unit,
) : ViewModel() {
    val childHint: StateFlow<ChildHint?> = children.childHint(childId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** Null until it has been read. */
    val reminder: StateFlow<PhotoReminderState?> = reminders.reminder(childId, LocalDate.now())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun turnOn(interval: PhotoInterval) = launchChange {
        reminders.turnOn(childId, interval, LocalDate.now())
        onChanged()
    }

    fun turnOff() = launchChange {
        reminders.turnOff(childId)
        onChanged()
    }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                PhotoReminderViewModel(
                    childId = childId,
                    children = app.container.children,
                    reminders = app.container.photoReminders,
                    onChanged = { PhotoReminderWorker.schedule(app) },
                )
            }
        }
    }
}

/**
 * The photo reminder of a child on this phone (TL-07). Android is asked for the permission to notify
 * only when it is turned on; without it, the reminder stays off.
 */
@Composable
fun PhotoReminderScreen(
    childId: String,
    onBack: () -> Unit,
    viewModel: PhotoReminderViewModel = viewModel(factory = PhotoReminderViewModel.factory(childId)),
) {
    val context = LocalContext.current
    val childHint by viewModel.childHint.collectAsStateWithLifecycle()
    val current by viewModel.reminder.collectAsStateWithLifecycle()

    // Read again after a visit to the settings of the phone.
    var canNotify by remember { mutableStateOf(context.canNotifyAboutPhotos()) }
    LifecycleResumeEffect(Unit) {
        canNotify = context.canNotifyAboutPhotos()
        onPauseOrDispose {}
    }
    var wasRefused by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.RequestPermission() },
        onResult = { isGranted ->
            wasRefused = !isGranted
            if (isGranted) viewModel.turnOn(current?.interval ?: PhotoInterval.MONTH)
        },
    )

    fun turnOn(interval: PhotoInterval) {
        if (context.canNotifyAboutPhotos()) {
            viewModel.turnOn(interval)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.areNotificationsOn()) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            wasRefused = true
        }
    }

    SecondaryScreenScaffold(title = stringResource(R.string.photos_reminder_open), onBack = onBack) { padding ->
        val reminder = current ?: return@SecondaryScreenScaffold
        val today = rememberToday()
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            ChildHintText(childHint)
            SettingsSwitchRow(
                title = R.string.photos_reminder_switch,
                summary = R.string.photos_reminder_summary,
                checked = reminder.isOn,
                onCheckedChange = { isOn -> if (isOn) turnOn(reminder.interval) else viewModel.turnOff() },
            )
            if (!canNotify && (wasRefused || reminder.isOn)) NotificationsOff()
            val nextDue = reminder.nextDue
            if (nextDue != null) {
                Column(Modifier.selectableGroup()) {
                    PhotoInterval.entries.forEach { interval ->
                        ChoiceRow(
                            label = interval.label,
                            isSelected = interval == reminder.interval,
                            // Not if it is this one already: that would start counting again.
                            onSelect = { if (interval != reminder.interval) viewModel.turnOn(interval) },
                        )
                    }
                }
                // One that is due is shown this morning or the next.
                val shownOn = if (nextDue.isBefore(today)) today else nextDue
                Hint(stringResource(R.string.photos_reminder_next, formatDate(shownOn)))
            }
        }
    }
}

@get:StringRes
private val PhotoInterval.label: Int
    get() = when (this) {
        PhotoInterval.WEEK -> R.string.photos_reminder_week
        PhotoInterval.MONTH -> R.string.photos_reminder_month
        PhotoInterval.THREE_MONTHS -> R.string.photos_reminder_three_months
    }

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Why there can be no reminder, with the way to change it. */
@Composable
private fun NotificationsOff() {
    val context = LocalContext.current
    Hint(stringResource(R.string.photos_reminder_refused))
    TextButton(
        onClick = { context.openNotificationSettings() },
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.photos_reminder_settings))
    }
}

private fun Context.areNotificationsOn(): Boolean =
    getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

/** The parents can also turn off only the photo reminders, in the settings of the phone. */
private fun Context.canNotifyAboutPhotos(): Boolean {
    val channel = getSystemService(NotificationManager::class.java)
        ?.getNotificationChannel(NotificationChannels.PHOTO_REMINDERS)
    return areNotificationsOn() && channel?.importance != NotificationManager.IMPORTANCE_NONE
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
