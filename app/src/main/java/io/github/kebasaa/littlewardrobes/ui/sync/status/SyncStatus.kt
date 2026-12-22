package io.github.kebasaa.littlewardrobes.ui.sync.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncProblem
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncProgress
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncStep
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.rememberNotificationAccess
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * While the app is on screen, this phone answers the other phones of the household that sync with it (work_plan.md
 * B8 "Triggers and status"). It starts no sync itself. Nothing while no phone is paired.
 */
@Composable
fun SyncWhileOpen() {
    val container = (LocalContext.current.applicationContext as LittleWardrobesApp).container
    val scope = rememberCoroutineScope()
    LifecycleStartEffect(container) {
        val job = scope.launch {
            container.peers.trusted.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { isPaired ->
                if (isPaired) container.sync.whileOpen()
            }
        }
        onStopOrDispose { job.cancel() }
    }
}

/**
 * The sync icon in the top bar (SYNC-13): turning while it syncs, a warning when there is something to review or a
 * problem the parents have to solve; otherwise nothing. Opens the Household screen.
 */
@Composable
fun SyncIndicator(
    onClick: () -> Unit,
    viewModel: SyncIndicatorViewModel = viewModel(factory = SyncIndicatorViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val (icon, description) = when (val shown = state) {
        SyncIndicatorState.Idle -> return
        is SyncIndicatorState.Running -> R.drawable.ic_sync to stringResource(R.string.sync_indicator_running)
        is SyncIndicatorState.Attention -> R.drawable.ic_sync_problem to if (shown.toReview > 0) {
            pluralStringResource(R.plurals.sync_review_count, shown.toReview, shown.toReview)
        } else {
            stringResource(R.string.sync_indicator_problem)
        }
    }
    IconButton(onClick = onClick) {
        Box(contentAlignment = Alignment.Center) {
            val fraction = (state as? SyncIndicatorState.Running)?.fraction
            if (fraction != null) {
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 2.dp,
                )
            }
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}

/** The sync part of the Household screen: each phone, "Sync now", and what there is to review. */
@Composable
fun SyncStatusSection(
    onReview: () -> Unit,
    viewModel: SyncStatusViewModel = viewModel(factory = SyncStatusViewModel.Factory),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val shown = ui ?: return
    if (shown.peers.isEmpty() && shown.toReview == 0) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sync_status_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                .semantics { heading() },
        )
        shown.peers.forEach { PeerStatusRow(it) }
        if (shown.toReview > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.sync_review_count, shown.toReview, shown.toReview),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onReview, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sync_review_button))
                }
            }
        }
        if (shown.peers.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = viewModel::syncNow,
                    enabled = !shown.isSyncing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (shown.isSyncing) R.string.sync_running else R.string.sync_now))
                }
                if (shown.canStop) {
                    OutlinedButton(
                        onClick = viewModel::stop,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.sync_stop))
                    }
                }
                shown.result?.let { result ->
                    Text(
                        text = stringResource(
                            when (result) {
                                SyncNowResult.DONE -> R.string.sync_now_done
                                SyncNowResult.NOT_FOUND -> R.string.sync_now_not_found
                                SyncNowResult.FAILED -> R.string.sync_now_failed
                                SyncNowResult.STOPPED -> R.string.sync_now_stopped
                                SyncNowResult.BUSY -> R.string.sync_now_busy
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        // Read out when a sync has ended.
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Text(
                    text = stringResource(R.string.sync_status_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DailySyncRow(isOn = shown.isDaily, onChange = viewModel::setDailySync)
        }
    }
}

/**
 * "Sync once a day", with the whole row as the switch. Turning it on also asks for the permission to notify, to say
 * that there is something to review; the sync works without it. A phone with viewing only reviews nothing.
 */
@Composable
private fun DailySyncRow(isOn: Boolean, onChange: (Boolean) -> Unit) {
    val access = rememberNotificationAccess(NotificationChannels.SYNC, onGranted = {})
    val canReview = LocalCanChange.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = isOn,
                role = Role.Switch,
                onValueChange = { on ->
                    onChange(on)
                    if (on && canReview) access.request()
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(R.string.sync_daily_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.sync_daily_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = isOn, onCheckedChange = null)
    }
}

@Composable
private fun PeerStatusRow(status: PeerStatus) {
    val last = status.lastSyncAt?.atZone(ZoneId.systemDefault())
        ?.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            // The phone and how its sync stands are read out together.
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(status.device.name, style = MaterialTheme.typography.bodyLarge)
        val progress = status.progress
        Text(
            text = when {
                status.isRunning && progress != null -> progressText(progress)
                status.isRunning -> stringResource(R.string.sync_running)
                last != null -> stringResource(R.string.sync_last, last)
                else -> stringResource(R.string.sync_never)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status.isRunning) {
            val total = progress?.total
            if (progress != null && total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { progress.done.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
        }
        status.problem?.takeUnless { status.isRunning }?.let { problem ->
            Text(
                text = stringResource(problemText(problem)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "120 of 300 changes received", "12 of 40 photos and videos", "30 of 80 changes sent". */
@Composable
private fun progressText(progress: SyncProgress): String {
    val total = progress.total
    return when (progress.step) {
        SyncStep.CHANGES -> if (total == null) {
            stringResource(R.string.sync_progress_changes, progress.done)
        } else {
            pluralStringResource(R.plurals.sync_progress_changes_of, total, progress.done, total)
        }
        SyncStep.MEDIA -> {
            val all = total ?: progress.done
            pluralStringResource(R.plurals.sync_progress_media, all, progress.done, all)
        }
        SyncStep.SENDING -> if (total == null) {
            stringResource(R.string.sync_progress_sending, progress.done)
        } else {
            pluralStringResource(R.plurals.sync_progress_sending_of, total, progress.done, total)
        }
    }
}

private fun problemText(problem: SyncProblem): Int = when (problem) {
    SyncProblem.NOT_FOUND -> R.string.sync_problem_not_found
    SyncProblem.BROKEN_OFF -> R.string.sync_problem_broken_off
    SyncProblem.OTHER_VERSION -> R.string.sync_problem_version
    SyncProblem.OTHER_HOUSEHOLD -> R.string.sync_problem_other_household
    SyncProblem.NOT_PAIRED -> R.string.sync_problem_not_paired
    SyncProblem.BUSY -> R.string.sync_problem_busy
    SyncProblem.STOPPED -> R.string.sync_problem_stopped
}
