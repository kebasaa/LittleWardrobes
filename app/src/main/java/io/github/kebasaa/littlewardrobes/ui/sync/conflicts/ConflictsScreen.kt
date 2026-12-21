package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold

/**
 * "After syncing": the values two phones changed at the same time, and the profiles deleted on another phone
 * (SYNC-11, CHD-10). One value was kept everywhere already; here the parents choose the right one.
 */
@Composable
fun ConflictsScreen(
    onBack: () -> Unit,
    viewModel: ConflictsViewModel = viewModel(factory = ConflictsViewModel.Factory),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.sync_conflicts_title), onBack = onBack) { padding ->
        val shown = ui
        when {
            shown == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            // A phone with viewing only decides nothing (SYNC-15).
            shown.isEmpty || !LocalCanChange.current -> Text(
                text = stringResource(R.string.sync_conflicts_none),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            else -> Review(shown, viewModel, padding)
        }
    }
}

@Composable
private fun Review(shown: ReviewUi, viewModel: ConflictsViewModel, padding: PaddingValues) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(shown.deletions, key = { deletionKey(it.profile) }) { deletion ->
            DeletionCard(
                deletion,
                onDelete = { viewModel.delete(deletion.profile) },
                onKeep = { viewModel.keepProfile(deletion.profile) },
            )
        }
        if (shown.conflicts.isNotEmpty()) {
            item(key = "intro") {
                Text(stringResource(R.string.sync_conflicts_intro), style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(shown.conflicts, key = { it.id }) { conflict ->
            ConflictCard(
                conflict,
                onKeep = { viewModel.keep(conflict.id) },
                onTakeOther = { viewModel.takeOther(conflict.id) },
            )
        }
    }
}

@Composable
private fun ConflictCard(conflict: ConflictText, onKeep: () -> Unit, onTakeOther: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = conflict.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(conflict.question, style = MaterialTheme.typography.titleMedium)
            if (conflict.isRemoval) {
                // The two answers are the values: "Keep it" and "Remove it", whichever is there now first.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onKeep, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(conflict.kept)
                    }
                    OutlinedButton(onClick = onTakeOther, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(conflict.other)
                    }
                }
            } else {
                Choice(stringResource(R.string.sync_conflict_now, conflict.kept), R.string.sync_conflict_keep, onKeep)
                Choice(
                    stringResource(R.string.sync_conflict_also, conflict.other),
                    R.string.sync_conflict_take,
                    onTakeOther,
                )
            }
        }
    }
}

@Composable
private fun Choice(value: String, button: Int, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TextButton(
            onClick = onClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(max = 160.dp),
        ) {
            Text(stringResource(button), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DeletionCard(deletion: DeletionText, onDelete: () -> Unit, onKeep: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(deletion.question, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.sync_deleted_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onKeep, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sync_deleted_keep))
                }
                OutlinedButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sync_deleted_delete))
                }
            }
        }
    }
}

private fun deletionKey(profile: ProfileKey): String = "deleted:${profile.kind}:${profile.id}"
