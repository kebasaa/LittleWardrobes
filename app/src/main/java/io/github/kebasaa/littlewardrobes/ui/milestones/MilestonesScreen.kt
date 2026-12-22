package io.github.kebasaa.littlewardrobes.ui.milestones

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.ui.common.ActionMenu
import io.github.kebasaa.littlewardrobes.ui.common.AddButton
import io.github.kebasaa.littlewardrobes.ui.common.CategoryHeader
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.SearchField
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneEntry
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneFilter
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneType
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import io.github.kebasaa.littlewardrobes.ui.milestones.record.label
import io.github.kebasaa.littlewardrobes.ui.milestones.record.milestoneEntries
import io.github.kebasaa.littlewardrobes.ui.milestones.record.narrowedTo
import io.github.kebasaa.littlewardrobes.ui.milestones.record.rememberMilestoneTexts
import io.github.kebasaa.littlewardrobes.ui.timeline.EntryRoute
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Milestones tab shows of the current child. */
data class MilestonesState(
    val child: ChildEntity,
    /** By domain, each milestone with what is recorded of it. */
    val entries: List<MilestoneEntry>,
    /** The parents' own milestones that are archived and not recorded for this child. */
    val archived: List<MilestoneType>,
)

/** The milestones of the current child; follows the child switcher. */
@OptIn(ExperimentalCoroutinesApi::class)
class MilestonesViewModel(
    profiles: ProfileRepository,
    private val milestones: MilestoneRepository,
    catalogue: Deferred<MilestoneCatalogue>,
) : ViewModel() {
    /** Null until everything has been read, and while no child is current. */
    val state: StateFlow<MilestonesState?> = profiles.currentChild
        .flatMapLatest { child ->
            if (child == null) {
                flowOf<MilestonesState?>(null)
            } else {
                combine(milestones.records(child.id), milestones.ownMilestones) { records, own ->
                    val recordedKeys = records.map { it.definitionKey }.toSet()
                    MilestonesState(
                        child = child,
                        entries = milestoneEntries(catalogue.await(), own, records),
                        archived = own.map { MilestoneType(MilestoneRecordEntity.customKey(it.id), own = it) }
                            .filter { it.isArchived && it.definitionKey !in recordedKeys },
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The own milestone just archived, for the message that offers to undo it. */
    var archivedId: String? by mutableStateOf(null)
        private set

    fun undoRemoval(recordId: String) = launchChange { milestones.restore(recordId) }

    fun archive(milestoneId: String) = launchChange {
        milestones.archiveOwn(milestoneId)
        archivedId = milestoneId
    }

    fun unarchive(milestoneId: String) = launchChange { milestones.unarchiveOwn(milestoneId) }

    fun onArchivedHandled() {
        archivedId = null
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                MilestonesViewModel(container.profiles, container.milestones, container.milestoneCatalogue)
            }
        }
    }
}

/**
 * The Milestones tab (MS-01, MS-03): all milestones by domain, with a date or an age beside those the
 * child has reached. A tap records one, or opens its record. It says nothing about the others: no
 * ages, no order to follow and nothing that looks missing.
 *
 * @param onOpen shows the screen of a route.
 * @param upcoming the place for the typical ages of WP-4.3, at the top of the whole list. It scrolls
 *   away with the rest, and takes no room while it is empty.
 */
@Composable
fun MilestonesScreen(
    onOpen: (route: Any) -> Unit,
    removal: Removal,
    upcoming: @Composable (MilestonesState) -> Unit = {},
    viewModel: MilestonesViewModel = viewModel(factory = MilestonesViewModel.Factory),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    val archivedId = viewModel.archivedId
    UndoRemoval(
        removal = if (archivedId == null) removal else Removal(archivedId, viewModel::onArchivedHandled),
        message = stringResource(
            if (archivedId == null) R.string.milestones_record_removed else R.string.milestones_own_archived,
        ),
        onUndo = { id -> if (archivedId == null) viewModel.undoRemoval(id) else viewModel.unarchive(id) },
        modifier = Modifier.imePadding(),
    ) {
        // Another child starts at the top again, without a search.
        key(state.child.id) {
            ChildMilestones(
                state = state,
                onOpen = onOpen,
                upcoming = upcoming,
                onArchive = viewModel::archive,
                onUnarchive = viewModel::unarchive,
            )
        }
    }
}

@Composable
private fun BoxScope.ChildMilestones(
    state: MilestonesState,
    onOpen: (route: Any) -> Unit,
    upcoming: @Composable (MilestonesState) -> Unit,
    onArchive: (milestoneId: String) -> Unit,
    onUnarchive: (milestoneId: String) -> Unit,
) {
    val child = state.child
    var query by rememberSaveable { mutableStateOf("") }
    var choice by rememberSaveable { mutableStateOf<MilestoneFilter?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val texts = rememberMilestoneTexts()
    val resources = LocalResources.current
    val isSearching = query.isNotBlank()
    val isByDomain = isSearching || choice != MilestoneFilter.RECORDED
    val isWhole = !isSearching && choice == null
    // A phone with viewing only records nothing: only what is recorded opens there, to look at it.
    val canChange = LocalCanChange.current
    // A search covers everything, whatever was chosen before.
    val groups: List<List<MilestoneEntry>> = remember(state, texts, query, choice) {
        val shown = if (isSearching) {
            texts.search(state.entries, query)
        } else {
            state.entries.narrowedTo(choice, child.birthDate)
        }
        if (isByDomain) shown.groupBy { it.type.domain }.values.toList() else listOf(shown)
    }

    fun actionsFor(type: MilestoneType): List<MenuAction> {
        val own = type.own ?: return emptyList()
        return listOf(
            MenuAction(R.string.milestones_own_edit) { onOpen(OwnMilestoneRoute(child.id, own.id)) },
            if (type.isArchived) {
                MenuAction(R.string.milestones_own_unarchive) { onUnarchive(own.id) }
            } else {
                MenuAction(R.string.milestones_own_archive) { onArchive(own.id) }
            },
        )
    }

    Column {
        SearchField(
            query = query,
            onChange = {
                query = it
                // The best start for the new results, however far down the list was before.
                scope.launch { listState.scrollToItem(0) }
            },
            placeholder = stringResource(R.string.milestones_search),
        )
        LazyColumn(
            state = listState,
            // Room for the button, so that it never covers the last row.
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (!isSearching) {
                item(key = "choice") {
                    Filters(
                        selected = choice,
                        onSelect = {
                            choice = it
                            scope.launch { listState.scrollToItem(0) }
                        },
                    )
                }
            }
            if (isWhole) {
                item(key = "upcoming") { upcoming(state) }
                if (state.entries.none { it.record != null }) {
                    item(key = "hint") {
                        val hint = if (canChange) R.string.milestones_hint else R.string.milestones_hint_viewer
                        Hint(stringResource(hint))
                    }
                }
            }
            if (groups.all { it.isEmpty() }) {
                item(key = "nothing") {
                    if (isSearching) {
                        NothingFound(
                            query = query.trim(),
                            onOwnMilestone = { onOpen(OwnMilestoneRoute(child.id, name = query.trim())) }
                                .takeIf { canChange },
                        )
                    } else {
                        Hint(
                            stringResource(
                                if (canChange) {
                                    R.string.milestones_none_recorded
                                } else {
                                    R.string.milestones_none_recorded_viewer
                                },
                            ),
                        )
                    }
                }
            }
            groups.forEach { group ->
                if (isByDomain) {
                    val domain = group.first().type.domain
                    item(key = "domain-${domain?.name}", contentType = "domain") {
                        CategoryHeader(stringResource(domain?.label ?: R.string.milestones_domain_unknown))
                    }
                }
                items(group, key = { it.type.definitionKey }, contentType = { "milestone" }) { entry ->
                    val definitionKey = entry.type.definitionKey
                    val recordId = entry.record?.id
                    val route = when {
                        canChange -> MilestoneFormRoute(child.id, definitionKey, recordId)
                        recordId != null -> EntryRoute(child.id, recordId, definitionKey)
                        else -> null
                    }
                    MilestoneRow(
                        name = texts.nameOf(entry.type),
                        details = listOfNotNull(
                            entry.record?.let { achievedText(resources, it.achieved, child.birthDate) },
                            if (isSearching) texts.matchedDescription(entry.type, query) else null,
                        ),
                        isRecorded = entry.record != null,
                        actions = actionsFor(entry.type),
                        onClick = route?.let { { onOpen(it) } },
                    )
                }
            }
            if (isWhole && state.archived.isNotEmpty()) {
                item(key = "archived") {
                    ArchivedButton(isOpen = showArchived, onClick = { showArchived = !showArchived })
                }
                if (showArchived) {
                    items(
                        items = state.archived,
                        key = { "archived-${it.definitionKey}" },
                        contentType = { "milestone" },
                    ) { type ->
                        MilestoneRow(
                            name = texts.nameOf(type),
                            details = emptyList(),
                            isRecorded = false,
                            actions = actionsFor(type),
                            onClick = null,
                        )
                    }
                }
            }
        }
    }
    if (!isSearching) {
        AddButton(
            text = stringResource(R.string.milestones_own_add),
            // With the domain in view, if there is only one.
            onClick = { onOpen(OwnMilestoneRoute(child.id, domain = choice?.domain?.name)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        )
    }
}


/** One line that scrolls sideways. A tap on the chosen one shows everything again. */
@Composable
private fun Filters(selected: MilestoneFilter?, onSelect: (MilestoneFilter?) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        MilestoneFilter.entries.forEach { option ->
            val isSelected = option == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(if (isSelected) null else option) },
                label = { Text(stringResource(option.label)) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * One milestone. A recorded one has a tick and says when; the others have no mark at all, so that
 * nothing looks like a task that is still open.
 *
 * @param onClick null for an archived one, which has only its [actions], and on a phone with viewing only for one
 *   that is not recorded.
 */
@Composable
private fun MilestoneRow(
    name: String,
    details: List<String>,
    isRecorded: Boolean,
    actions: List<MenuAction>,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val clickLabel = stringResource(if (isRecorded) R.string.milestones_open else R.string.milestones_record)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = clickLabel, onClick = onClick))
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            details.forEach { line ->
                Text(text = line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        ActionMenu(actions, stringResource(R.string.milestones_own_actions, name))
        if (isRecorded) {
            Spacer(Modifier.width(12.dp))
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.milestones_recorded),
                tint = colors.secondary,
            )
        }
    }
}

@Composable
private fun ArchivedButton(isOpen: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .padding(start = 4.dp, top = 16.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(if (isOpen) R.string.milestones_archived_hide else R.string.milestones_archived_show))
    }
}

/** @param onOwnMilestone null on a phone with viewing only: there is no button then. */
@Composable
private fun NothingFound(query: String, onOwnMilestone: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        Text(
            text = stringResource(R.string.milestones_nothing_found, query),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (onOwnMilestone != null) {
            Button(onClick = onOwnMilestone, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.milestones_own_from_search), textAlign = TextAlign.Center)
            }
        }
    }
}
