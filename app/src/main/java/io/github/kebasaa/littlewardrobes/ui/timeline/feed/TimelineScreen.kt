package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import io.github.kebasaa.littlewardrobes.data.repo.TimelineRepository
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.growth.MeasurementFormRoute
import io.github.kebasaa.littlewardrobes.ui.growth.SizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoeSizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.milestones.MilestoneFormRoute
import io.github.kebasaa.littlewardrobes.ui.milestones.record.rememberMilestoneTexts
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyEntryRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotoFormRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotosRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.EntryRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.EventFormRoute
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the Timeline tab shows of the current child. */
data class TimelineState(
    val child: ChildEntity,
    /** Newest first. */
    val entries: List<TimelineEntry>,
    val slots: SizeSlots,
    val shoeSizes: ShoeSizes,
    val milestones: MilestoneCatalogue,
)

/** The timeline of the current child; follows the child switcher. */
@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModel(
    profiles: ProfileRepository,
    private val timeline: TimelineRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
    milestones: Deferred<MilestoneCatalogue>,
) : ViewModel() {
    /** Null until everything has been read, and while no child is current. */
    val state: StateFlow<TimelineState?> = profiles.currentChild
        .flatMapLatest { child ->
            if (child == null) {
                flowOf<TimelineState?>(null)
            } else {
                timeline.entries(child.id).map { entries ->
                    TimelineState(
                        child = child,
                        entries = entries,
                        slots = slots.await(),
                        shoeSizes = shoeSizes.await(),
                        milestones = milestones.await(),
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** Read only for the cards in view. */
    fun picture(assetId: String): Flow<MediaAssetEntity?> = timeline.picture(assetId)

    fun undoRemoval(id: String) = launchChange { timeline.restore(id) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                TimelineViewModel(
                    profiles = container.profiles,
                    timeline = container.timeline,
                    slots = container.sizeSlots,
                    shoeSizes = container.shoeSizes,
                    milestones = container.milestoneCatalogue,
                )
            }
        }
    }
}

/**
 * The Timeline tab (TL-01, TL-03): everything recorded for the current child, newest first, below the
 * year it was in, and at the end the pregnancy (PREG-09). A tap opens the entry in its feature.
 *
 * @param onOpen shows the screen of a route.
 * @param removals what each kind of form has removed. The undo is offered for one after the other.
 * @param addButton what adds photos and events of the child: a floating button in the corner. The list
 *   leaves room below its last card for it.
 */
@Composable
fun TimelineScreen(
    onOpen: (route: Any) -> Unit,
    removals: List<Removal>,
    addButton: @Composable (ChildEntity) -> Unit = {},
    viewModel: TimelineViewModel = viewModel(factory = TimelineViewModel.Factory),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    UndoRemoval(
        removal = removals.firstOrNull { it.id != null } ?: Removal(null) {},
        message = stringResource(R.string.timeline_removed),
        onUndo = viewModel::undoRemoval,
    ) {
        // Another child starts at the top again, without a filter.
        key(state.child.id) { ChildTimeline(state, viewModel::picture, onOpen) }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            addButton(state.child)
        }
    }
}

@Composable
private fun ChildTimeline(
    state: TimelineState,
    picture: (assetId: String) -> Flow<MediaAssetEntity?>,
    onOpen: (route: Any) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(emptySet<TimelineFilter>()) }
    val listState = rememberLazyListState()
    val milestoneTexts = rememberMilestoneTexts()
    val today = rememberToday()
    if (state.entries.isEmpty()) {
        EmptyTimeline()
        return
    }

    val filters = remember(state.entries) { state.entries.usefulFilters() }
    // A chosen one can have lost its last entry. It comes back with the entry, e.g. with the undo.
    val active = chosen intersect filters.toSet()
    val years = remember(state.entries, active) { state.entries.narrowedTo(active).byYear() }
    val yearNames = years.associate { it.year to headingText(it.year, state.child.birthDate, today) }
    val canChange = LocalCanChange.current

    Column(Modifier.fillMaxSize()) {
        // One filter alone would show the same as none.
        if (filters.size > 1) {
            Filters(
                filters = filters,
                active = active,
                onToggle = { filter ->
                    chosen = if (filter in active) chosen - filter else chosen + filter
                    // To the top, whatever comes in above the heading that is there now.
                    listState.requestScrollToItem(0)
                },
            )
        }
        LazyColumn(
            state = listState,
            // Room for the button, so that it never covers the last card.
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            years.forEach { section ->
                stickyHeader(key = "year-${section.year}", contentType = "year") {
                    YearHeading(
                        name = yearNames.getValue(section.year),
                        yearNames = yearNames,
                        onJump = { year -> listState.requestScrollToItem(years.headingIndex(year)) },
                    )
                }
                items(section.entries, key = { it.row.id }, contentType = { it.row.kind }) { entry ->
                    val route = if (canChange) routeOf(entry, state) else viewingRouteOf(entry, state)
                    TimelineCard(
                        entry = entry,
                        state = state,
                        milestoneTexts = milestoneTexts,
                        picture = picture,
                        onClick = if (route == null) null else ({ onOpen(route) }),
                    )
                }
            }
        }
    }
}

/**
 * The screen of an entry, in the feature that owns it. Null if there is nothing to open: the card
 * then does not react to a tap.
 */
private fun routeOf(entry: TimelineEntry, state: TimelineState): Any? {
    val row = entry.row
    val childId = state.child.id
    return when (row.kind) {
        TimelineKind.MEASUREMENT -> MeasurementFormRoute(childId, row.id)
        // A size that only a newer version of the app knows cannot be shown in the form.
        TimelineKind.CLOTHING_SIZE ->
            if (row.subject?.let { state.slots[it] } == null) null else SizeFormRoute(childId, row.id)
        TimelineKind.SHOE_SIZE ->
            if (row.subject?.let { state.shoeSizes[it] } == null) null else ShoeSizeFormRoute(childId, row.id)
        TimelineKind.MILESTONE ->
            row.subject?.let { MilestoneFormRoute(childId, definitionKey = it, recordId = row.id) }
        // In the series of all photos. An entry that has lost its photo can only be found in its form.
        TimelineKind.CHILD_PHOTO ->
            if (row.thumbnailAssetId == null) {
                ChildPhotoFormRoute(childId, row.id)
            } else {
                ChildPhotosRoute(childId, row.id)
            }
        TimelineKind.OTHER_EVENT -> EventFormRoute(childId, row.id)
        TimelineKind.PREGNANCY_ENTRY ->
            entry.pregnancy?.let { PregnancyEntryRoute(it.profile.pregnancy.id, row.id) }
    }
}

/**
 * As [routeOf] for a phone with viewing only (SYNC-15), where the forms are closed. Null for what the card shows
 * completely, and for an entry of the pregnancy.
 */
private fun viewingRouteOf(entry: TimelineEntry, state: TimelineState): Any? {
    val row = entry.row
    val childId = state.child.id
    return when (row.kind) {
        TimelineKind.MILESTONE -> row.subject?.let { EntryRoute(childId, row.id, definitionKey = it) }
        TimelineKind.CHILD_PHOTO ->
            if (row.thumbnailAssetId == null) EntryRoute(childId, row.id) else ChildPhotosRoute(childId, row.id)
        TimelineKind.OTHER_EVENT -> EntryRoute(childId, row.id)
        TimelineKind.MEASUREMENT, TimelineKind.CLOTHING_SIZE, TimelineKind.SHOE_SIZE,
        TimelineKind.PREGNANCY_ENTRY,
        -> null
    }
}

/** One line that scrolls sideways and stays above the list. Each is switched on and off by itself. */
@Composable
private fun Filters(
    filters: List<TimelineFilter>,
    active: Set<TimelineFilter>,
    onToggle: (TimelineFilter) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        filters.forEach { filter ->
            val isActive = filter in active
            FilterChip(
                selected = isActive,
                onClick = { onToggle(filter) },
                label = { Text(stringResource(filter.label)) },
                leadingIcon = if (isActive) {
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

/** "2026 · Age 0–1", or "Pregnancy" without a [year]. */
@Composable
private fun headingText(year: Int?, birthDate: LocalDate?, today: LocalDate): String {
    if (year == null) return stringResource(R.string.pregnancy_title)
    val ages = birthDate?.let { agesIn(year, it, today) } ?: return year.toString()
    val ageText = if (ages.first == ages.last) {
        stringResource(R.string.timeline_age, ages.first)
    } else {
        stringResource(R.string.timeline_ages, ages.first, ages.last)
    }
    return stringResource(R.string.timeline_year_age, year.toString(), ageText)
}

/**
 * The year of the cards below it, with the child's age in it, or the pregnancy. It stays at the top while
 * they scroll, and a tap on it jumps to another one of [yearNames].
 */
@Composable
private fun YearHeading(name: String, yearNames: Map<Int?, String>, onJump: (year: Int?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val canJump = yearNames.size > 1
    var isOpen by remember { mutableStateOf(false) }
    val jumpLabel = stringResource(R.string.timeline_jump)
    Box(
        Modifier
            .fillMaxWidth()
            // The cards scroll away behind it.
            .background(colors.background),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (canJump) {
                        Modifier.clickable(onClickLabel = jumpLabel, onClick = { isOpen = true })
                    } else {
                        Modifier
                    },
                )
                .semantics(mergeDescendants = true) { heading() }
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (canJump) {
                Icon(
                    painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                    contentDescription = null,
                    tint = colors.primary,
                )
            }
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            yearNames.forEach { (year, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        isOpen = false
                        onJump(year)
                    },
                )
            }
        }
    }
}

/** In place of a timeline without entries: says what will appear here by itself. */
@Composable
private fun EmptyTimeline() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_timeline),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.timeline_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (LocalCanChange.current) R.string.timeline_empty_text else R.string.timeline_empty_viewer,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
