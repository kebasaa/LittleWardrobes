package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.ui.common.ProfileRow
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ManageChildrenState(val children: List<ChildProfile>, val archived: List<ChildProfile>)

class ManageChildrenViewModel(
    private val children: ChildRepository,
    profiles: ProfileRepository,
    /** The photo reminder of a child that is there again goes on. */
    private val onRestored: () -> Unit,
) : ViewModel() {

    /** Null until the database has been read. */
    val state: StateFlow<ManageChildrenState?> =
        combine(profiles.children, profiles.archivedChildren) { current, archived ->
            ManageChildrenState(current, archived)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** Moves a child [by] places: -1 is up, 1 is down. */
    fun move(childId: String, by: Int) {
        val ids = state.value?.children.orEmpty().map { it.child.id }.toMutableList()
        val from = ids.indexOf(childId)
        val to = from + by
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { children.reorder(ids) }
    }

    fun restore(childId: String) {
        viewModelScope.launch {
            children.unarchive(childId)
            onRestored()
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                ManageChildrenViewModel(
                    children = app.container.children,
                    profiles = app.container.profiles,
                    onRestored = { PhotoReminderWorker.schedule(app) },
                )
            }
        }
    }
}

/** All children: tap to edit, arrows for the order, and the archived ones to restore (CHD-01). */
@Composable
fun ManageChildrenScreen(
    onBack: () -> Unit,
    onAddChild: () -> Unit,
    onEditChild: (childId: String) -> Unit,
    viewModel: ManageChildrenViewModel = viewModel(factory = ManageChildrenViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.children_manage), onBack = onBack) { padding ->
        val current = state ?: return@SecondaryScreenScaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            current.children.forEachIndexed { index, profile ->
                ChildRow(
                    profile = profile,
                    onEdit = { onEditChild(profile.child.id) },
                    onMoveUp = { viewModel.move(profile.child.id, -1) }.takeIf { index > 0 },
                    onMoveDown = { viewModel.move(profile.child.id, 1) }.takeIf { index < current.children.lastIndex },
                    canMove = current.children.size > 1,
                )
            }
            OutlinedButton(
                onClick = onAddChild,
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.children_add))
            }
            if (current.archived.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.children_archived),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { heading() },
                )
                current.archived.forEach { profile ->
                    ArchivedRow(profile, onRestore = { viewModel.restore(profile.child.id) })
                }
            }
        }
    }
}

@Composable
private fun ChildRow(
    profile: ChildProfile,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    canMove: Boolean,
) {
    val label = profileLabel(profile)
    ProfileRow(
        profile = profile,
        modifier = Modifier
            .clickable(onClickLabel = stringResource(R.string.children_edit_action), onClick = onEdit)
            .padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
    ) {
        if (canMove) {
            IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null) {
                Icon(painterResource(R.drawable.ic_arrow_upward), stringResource(R.string.children_move_up, label))
            }
            IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null) {
                Icon(painterResource(R.drawable.ic_arrow_downward), stringResource(R.string.children_move_down, label))
            }
        }
    }
}

@Composable
private fun ArchivedRow(profile: ChildProfile, onRestore: () -> Unit) {
    val description = stringResource(R.string.children_restore_description, profileLabel(profile))
    ProfileRow(
        profile = profile,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
    ) {
        TextButton(onClick = onRestore, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.children_restore))
        }
    }
}
