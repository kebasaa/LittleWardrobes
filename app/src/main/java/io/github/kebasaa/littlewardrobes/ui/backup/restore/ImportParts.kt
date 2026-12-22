package io.github.kebasaa.littlewardrobes.ui.backup.restore

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportCounts
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportProblem
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportProgress
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportReport
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportState
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportSummary
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportedProfile
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.NotificationsOffHint
import io.github.kebasaa.littlewardrobes.ui.common.rememberNotificationAccess
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** While a file is checked or imported. Keeps the screen on: Android stops apps in the background after a while. */
@Composable
internal fun ImportRunning(progress: ImportProgress, onCancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val fraction = progress.fraction
    val percent = ((fraction ?: 0f) * 100).roundToInt()
    val text = when (progress.step) {
        ImportProgress.Step.CHECKING ->
            if (fraction == null) {
                stringResource(R.string.backup_import_checking)
            } else {
                stringResource(R.string.backup_step_checking, percent)
            }
        ImportProgress.Step.COPYING -> stringResource(R.string.backup_import_copying, percent)
        ImportProgress.Step.SAVING -> stringResource(R.string.backup_import_saving)
    }
    SettingsSectionHeader(R.string.backup_import_running_title)
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = stringResource(R.string.backup_import_keep_open),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Not in the last step, which is short and done completely or not at all.
        if (progress.step != ImportProgress.Step.SAVING) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.backup_cancel))
            }
        }
    }
}

/**
 * What is in the file and what the import would do. Nothing was changed yet.
 *
 * @param onImport gets whether children and pregnancies come back that were deleted for good on this phone.
 */
@Composable
internal fun ImportSummaryCard(
    summary: ImportSummary,
    onImport: (bringBackDeleted: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    // Off: the user has deleted them, and nobody should have them back by accident.
    var bringBack by rememberSaveable { mutableStateOf(false) }
    val counts = if (bringBack) summary.countsWithDeleted else summary.counts

    SettingsSectionHeader(R.string.backup_import_summary_title)
    Lines(
        listOfNotNull(
            contentLine(summary),
            summary.profiles.takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.backup_import_profiles, namesOf(it)) },
        ),
    )
    if (summary.deletedHere.isNotEmpty()) {
        Subtitle(R.string.backup_import_deleted_title)
        Lines(listOf(stringResource(R.string.backup_import_deleted, namesOf(summary.deletedHere))))
        SettingsSwitchRow(
            title = R.string.backup_import_bring_back,
            summary = R.string.backup_import_bring_back_detail,
            checked = bringBack,
            onCheckedChange = { bringBack = it },
        )
    }
    Subtitle(R.string.backup_import_plan_title)
    Lines(
        listOfNotNull(stringResource(R.string.backup_import_nothing).takeIf { counts.isNothing }) +
            countLines(counts, isDone = false) +
            listOfNotNull(stringResource(R.string.backup_import_newer_stays).takeIf { !summary.isNewPhone }),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        if (!counts.isNothing) {
            Button(onClick = { onImport(bringBack) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.backup_import_start))
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (counts.isNothing) R.string.backup_result_close else R.string.backup_cancel))
        }
    }
}

/** "The whole household, exported on 18 December 2026" */
@Composable
private fun contentLine(summary: ImportSummary): String {
    val scope = stringResource(
        when (summary.scope) {
            ExportScope.Kind.HOUSEHOLD -> R.string.backup_import_scope_household
            ExportScope.Kind.CHILD -> R.string.backup_import_scope_child
            ExportScope.Kind.PREGNANCY -> R.string.backup_import_scope_pregnancy
        },
    )
    val date = summary.exportedAt?.atZone(ZoneId.systemDefault())?.toLocalDate() ?: return scope
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    return stringResource(R.string.backup_import_scope_date, scope, date.format(format))
}

@Composable
private fun namesOf(profiles: List<ImportedProfile>): String {
    val resources = LocalResources.current
    val today = rememberToday()
    val pregnancy = stringResource(R.string.pregnancy_title)
    return profiles.joinToString { profile ->
        val child = profile.child
        when {
            child != null -> childLabel(resources, child, number = null, today)
            profile.names.isEmpty() -> pregnancy
            else -> resources.getString(R.string.backup_import_pregnancy, profile.names.joinToString())
        }
    }
}

/** @param isDone whether it has happened, or only would. */
@Composable
private fun countLines(counts: ImportCounts, isDone: Boolean): List<String> {
    val lines = mutableListOf<String>()
    if (counts.added > 0) {
        val text = if (isDone) R.plurals.backup_import_was_added else R.plurals.backup_import_added
        lines += pluralStringResource(text, counts.added, counts.added)
    }
    if (counts.changed > 0) {
        val text = if (isDone) R.plurals.backup_import_was_changed else R.plurals.backup_import_changed
        lines += pluralStringResource(text, counts.changed, counts.changed)
    }
    if (counts.photos > 0) {
        val text = if (isDone) R.plurals.backup_import_was_copied else R.plurals.backup_import_copied
        lines += pluralStringResource(text, counts.photos, counts.photos)
    }
    if (counts.conflicts > 0) {
        val text = if (isDone) R.plurals.backup_import_had_conflicts else R.plurals.backup_import_conflicts
        lines += pluralStringResource(text, counts.conflicts, counts.conflicts)
    }
    if (counts.missingMedia > 0) {
        lines += pluralStringResource(R.plurals.backup_import_missing, counts.missingMedia, counts.missingMedia)
    }
    if (counts.damagedMedia > 0) {
        lines += pluralStringResource(R.plurals.backup_import_damaged, counts.damagedMedia, counts.damagedMedia)
    }
    return lines
}

/**
 * How the last import went; nothing if there was none. Stays until it is closed or the next one starts.
 *
 * @param onReview opens the page with the values that were changed in two places.
 */
@Composable
internal fun ImportResult(state: ImportState, onReview: () -> Unit, onClose: () -> Unit) {
    when (state) {
        ImportState.Idle, is ImportState.Running, is ImportState.Ready -> {}
        is ImportState.Done ->
            ResultCard(R.string.backup_import_done_title, doneLines(state.report), onClose) {
                if (state.report.counts.conflicts > 0) {
                    OutlinedButton(onClick = onReview, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.sync_review_button))
                    }
                }
                ReminderHint(state.report)
            }
        is ImportState.Stopped -> {
            val problem = state.problem
            ResultCard(
                title = if (problem == null) {
                    R.string.backup_import_cancelled_title
                } else {
                    R.string.backup_import_failed_title
                },
                lines = listOfNotNull(
                    problem?.let { stringResource(textOf(it)) },
                    stringResource(R.string.backup_import_unchanged),
                ),
                onClose = onClose,
            )
        }
    }
}

@StringRes
private fun textOf(problem: ImportProblem): Int = when (problem) {
    ImportProblem.NOT_AN_EXPORT -> R.string.backup_import_not_an_export
    ImportProblem.DAMAGED -> R.string.backup_import_file_damaged
    ImportProblem.NEWER -> R.string.backup_import_newer
    ImportProblem.UNREADABLE -> R.string.backup_import_unreadable
    ImportProblem.NO_SPACE -> R.string.backup_import_no_space
    ImportProblem.FAILED -> R.string.backup_import_failed
}

@Composable
private fun doneLines(report: ImportReport): List<String> =
    listOfNotNull(stringResource(R.string.backup_import_nothing).takeIf { report.counts.isNothing }) +
        countLines(report.counts, isDone = true) +
        listOfNotNull(
            report.broughtBack.takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.backup_import_back, namesOf(it)) },
            report.leftOut.takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.backup_import_stays_away, namesOf(it)) },
            stringResource(R.string.backup_import_reminders_lost).takeIf { report.isReminderLost },
        )

/** The reminders that came with the file, if Android does not show them. */
@Composable
private fun ReminderHint(report: ImportReport) {
    val photos = rememberNotificationAccess(NotificationChannels.PHOTO_REMINDERS, onGranted = {})
    val sizes = rememberNotificationAccess(NotificationChannels.SIZE_REMINDERS, onGranted = {})
    val blocked = when {
        report.photoReminders && !photos.canNotify -> photos
        report.sizeReminders && !sizes.canNotify -> sizes
        else -> return
    }
    Text(stringResource(R.string.backup_import_reminders), style = MaterialTheme.typography.bodyMedium)
    if (blocked.wasRefused) {
        NotificationsOffHint()
    } else {
        OutlinedButton(onClick = blocked.request, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.backup_import_allow_notifications))
        }
    }
}

@Composable
private fun ResultCard(
    @StringRes title: Int,
    lines: List<String>,
    onClose: () -> Unit,
    more: @Composable ColumnScope.() -> Unit = {},
) {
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
            more()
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
private fun Subtitle(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Lines(lines: List<String>) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}
