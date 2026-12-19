package io.github.kebasaa.littlewardrobes.ui.backup.export

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportProgress
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportReport
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportState
import io.github.kebasaa.littlewardrobes.data.backup.export.StopReason
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader
import kotlin.math.roundToInt

/** While an export is running. Keeps the screen on: Android stops apps in the background after a while. */
@Composable
internal fun ExportRunning(progress: ExportProgress, onCancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val percent = ((progress.fraction ?: 0f) * 100).roundToInt()
    val text = when (progress.step) {
        ExportProgress.Step.READING -> stringResource(R.string.backup_step_reading)
        ExportProgress.Step.WRITING -> stringResource(R.string.backup_step_writing, percent)
        ExportProgress.Step.CHECKING -> stringResource(R.string.backup_step_checking, percent)
    }
    SettingsSectionHeader(R.string.backup_running_title)
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        val fraction = progress.fraction
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = stringResource(R.string.backup_keep_open),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.backup_cancel))
        }
    }
}

/** How the last export went; nothing if there was none. Stays until it is closed or the next one starts. */
@Composable
internal fun ExportResult(state: ExportState, onClose: () -> Unit) {
    @StringRes val title: Int
    val lines: List<String>
    when (state) {
        ExportState.Idle, is ExportState.Running -> return
        is ExportState.Done -> {
            title = R.string.backup_done_title
            lines = doneLines(state.report)
        }
        is ExportState.Stopped -> {
            title = if (state.reason == StopReason.CANCELLED) {
                R.string.backup_cancelled_title
            } else {
                R.string.backup_failed_title
            }
            lines = stoppedLines(state)
        }
    }
    OutlinedCard(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        ) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            TextButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.backup_result_close))
            }
        }
    }
}

@Composable
private fun doneLines(report: ExportReport): List<String> = listOfNotNull(
    report.fileName?.let { stringResource(R.string.backup_done_name, it) } ?: stringResource(R.string.backup_done),
    report.missingMedia.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_missing_media, it, it) },
    report.damagedMedia.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_damaged_media, it, it) },
)

@Composable
private fun stoppedLines(state: ExportState.Stopped): List<String> {
    val reason = when (state.reason) {
        StopReason.CANCELLED -> null
        StopReason.INTERRUPTED -> R.string.backup_interrupted
        StopReason.READING -> R.string.backup_failed_reading
        StopReason.WRITING -> R.string.backup_failed_writing
        StopReason.CHECKING -> R.string.backup_failed_checking
    }
    val name = state.fileName
    val file = when {
        !state.isFileLeft -> stringResource(R.string.backup_file_removed)
        name == null -> stringResource(R.string.backup_file_left)
        else -> stringResource(R.string.backup_file_left_name, name)
    }
    return listOfNotNull(reason?.let { stringResource(it) }, file)
}
