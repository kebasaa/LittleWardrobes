package io.github.kebasaa.littlewardrobes.ui.timeline.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneType
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import io.github.kebasaa.littlewardrobes.ui.milestones.record.milestoneType
import io.github.kebasaa.littlewardrobes.ui.milestones.record.rememberMilestoneTexts
import io.github.kebasaa.littlewardrobes.ui.timeline.EntryRoute
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What [EntryScreen] shows. */
sealed interface EntryState {
    val birthDate: LocalDate?
    val media: List<LinkedMedia>

    data class OfMilestone(
        val type: MilestoneType,
        val record: MilestoneRecordEntity,
        override val birthDate: LocalDate?,
        override val media: List<LinkedMedia>,
    ) : EntryState

    data class OfEvent(
        val event: TimelineEventEntity,
        override val birthDate: LocalDate?,
        override val media: List<LinkedMedia>,
    ) : EntryState

    /** It was removed, on another phone. */
    data object Gone : EntryState {
        override val birthDate: LocalDate? = null
        override val media: List<LinkedMedia> = emptyList()
    }
}

class EntryViewModel(entry: Flow<EntryState>) : ViewModel() {
    /** Null until it has been read. */
    val state: StateFlow<EntryState?> =
        entry.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    companion object {
        fun factory(route: EntryRoute): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val milestone = route.definitionKey
                EntryViewModel(
                    if (milestone == null) {
                        container.eventEntry(route.childId, route.recordId)
                    } else {
                        container.milestoneEntry(route.childId, route.recordId, milestone)
                    },
                )
            }
        }
    }
}

private fun AppContainer.milestoneEntry(childId: String, recordId: String, definitionKey: String): Flow<EntryState> =
    combine(
        children.child(childId),
        milestones.records(childId),
        milestones.ownMilestones,
        milestones.media(recordId),
    ) { child, records, own, media ->
        val record = records.firstOrNull { it.id == recordId }
        if (record == null) {
            EntryState.Gone
        } else {
            val type = milestoneType(definitionKey, milestoneCatalogue.await(), own)
            EntryState.OfMilestone(type, record, child?.birthDate, media)
        }
    }

private fun AppContainer.eventEntry(childId: String, eventId: String): Flow<EntryState> = combine(
    children.child(childId),
    timelineEvents.event(eventId),
    timelineEvents.media(eventId),
) { child, event, media ->
    if (event == null || event.sync.deletedAt != null) {
        EntryState.Gone
    } else {
        EntryState.OfEvent(event, child?.birthDate, media)
    }
}

/**
 * A milestone or an event with its whole note, its photos and its videos, for a phone with viewing only (SYNC-15):
 * with full access they open in their forms, which that phone does not have.
 */
@Composable
fun EntryScreen(
    route: EntryRoute,
    onBack: () -> Unit,
    viewModel: EntryViewModel = viewModel(factory = EntryViewModel.factory(route)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val isGone = current is EntryState.Gone
    LaunchedEffect(isGone) { if (isGone) onBack() }
    val state = current ?: return
    val texts = rememberMilestoneTexts()
    val title: String
    val date: String
    val note: String?
    when (state) {
        is EntryState.OfMilestone -> {
            title = texts.nameOf(state.type)
            date = achievedText(LocalResources.current, state.record.achieved, state.birthDate)
            note = state.record.notes
        }
        is EntryState.OfEvent -> {
            val isPhoto = state.event.type == TimelineEventType.CHILD_PHOTO
            title = state.event.title?.takeIf { it.isNotBlank() }
                ?: stringResource(if (isPhoto) R.string.timeline_kind_photo else R.string.timeline_kind_event)
            date = dateAndAge(state.event.date, state.birthDate)
            note = state.event.description
        }
        EntryState.Gone -> return
    }
    SecondaryScreenScaffold(title = title, onBack = onBack) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(date, style = MaterialTheme.typography.titleMedium)
            if (!note.isNullOrBlank()) Text(note, style = MaterialTheme.typography.bodyLarge)
            MediaGallery(items = state.media.map { it.asGalleryItem() }, thumbnailSize = 144.dp)
        }
    }
}
