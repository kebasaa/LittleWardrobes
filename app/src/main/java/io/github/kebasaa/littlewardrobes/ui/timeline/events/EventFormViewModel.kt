package io.github.kebasaa.littlewardrobes.ui.timeline.events

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementRepository
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventDetails
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderNotification
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaChanges
import io.github.kebasaa.littlewardrobes.ui.common.media.mediaChanges
import io.github.kebasaa.littlewardrobes.ui.common.media.shownMedia
import io.github.kebasaa.littlewardrobes.ui.timeline.ChildPhotoFormRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.EventFormRoute
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Adds a child photo (TL-05) or another event (TL-04), or changes one. */
class EventFormViewModel(
    private val type: TimelineEventType,
    private val childId: String,
    /** Null: a new entry. */
    private val eventId: String?,
    private val savedState: SavedStateHandle,
    children: ChildRepository,
    private val events: TimelineEventRepository,
    private val measurements: MeasurementRepository,
    private val onPhotosAdded: () -> Unit = {},
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The entry is saved, or it is no longer there. */
        data object Closed : Result

        /** It was removed here, which the next screen offers to undo. */
        data class Removed(val eventId: String) : Result
    }

    /** The form and the entry as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: EventForm, val original: TimelineEventDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    /** Null until everything has been read. */
    var child: ChildEntity? by mutableStateOf(null)
        private set

    /** Which child this is about; null for an only one. */
    val childHint: StateFlow<ChildHint?> = children.childHint(childId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    val isNew: Boolean get() = eventId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: EventForm? get() = draft?.form?.takeIf { child != null }

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    private val attachedMedia: Flow<List<LinkedMedia>> =
        if (eventId == null) flowOf(emptyList<LinkedMedia>()) else events.media(eventId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val addedMedia: Flow<List<MediaAssetEntity>> =
        snapshotFlow { draft?.form?.addedMedia.orEmpty() }.flatMapLatest { events.addedMedia(it) }

    /** The photos and videos as they will be once the form is saved. */
    val media: StateFlow<List<GalleryItem>> =
        combine(snapshotFlow { draft?.form }, attachedMedia, addedMedia) { form, attached, added ->
            form?.shownMedia(attached, added).orEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    /** What was measured on the day of the photo, to be linked to it. */
    val measurementsOfDay: StateFlow<List<MeasurementEntity>> =
        combine(snapshotFlow { draft?.form }, measurements.measurements(childId)) { form, all ->
            if (form == null || form.isOfSeveralDays) {
                emptyList()
            } else {
                val date = form.date(today())
                all.filter { it.date == date && it.details.hasValue }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    init {
        viewModelScope.launch { load(children) }
    }

    private suspend fun load(children: ChildRepository) {
        val edited = eventId?.let { events.event(it).first() }
        val loaded = children.child(childId).first()
        if (loaded == null || (edited == null && !isNew)) {
            result = Result.Closed
            return
        }
        if (draft == null) {
            draft = if (edited == null) {
                // The date of a photo follows the photos until the parents choose one.
                val date = if (type == TimelineEventType.CHILD_PHOTO) null else today()
                Draft(EventForm(chosenDate = date), original = null)
            } else {
                // From the form rather than the row: spaces around a text do not count as changed.
                edited.details.toForm().let { Draft(it, original = it.details(today())) }
            }
        }
        child = loaded
    }

    fun edit(change: (EventForm) -> EventForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun addMedia(assets: List<MediaAssetEntity>) = edit { it.withMedia(assets, child?.birthDate, today()) }

    fun save() {
        val current = draft ?: return
        val child = child ?: return
        if (saving) return
        saving = true
        launchChange {
            val attached = attachedMedia.first()
            val media = current.form.mediaChanges(attached)
            val hasMedia = attached.size - media.detach.size + media.attach.size > 0
            if (isComplete(current.form, hasMedia, child)) {
                store(current, media)
                result = Result.Closed
            } else {
                failedSaves++
                saving = false
            }
        }
    }

    private fun isComplete(form: EventForm, hasMedia: Boolean, child: ChildEntity): Boolean {
        val hasContent = if (type == TimelineEventType.CHILD_PHOTO) hasMedia else form.title.isNotBlank()
        return hasContent && dateProblem(form.date(today()), child.birthDate, today()) == null
    }

    private suspend fun store(draft: Draft, media: MediaChanges) {
        val form = draft.form.withMeasurementOfDay()
        val details = form.details(today())
        when {
            eventId != null && draft.original != null ->
                events.update(eventId, draft.original, details, media.attach, media.detach)
            type == TimelineEventType.CHILD_PHOTO -> {
                events.addPhotos(childId, form.photoEntries(today()))
                onPhotosAdded()
            }
            else -> events.addEvent(childId, details, media.attach)
        }
    }

    /** Without the link if the date was changed to another day after the measurement was chosen. */
    private suspend fun EventForm.withMeasurementOfDay(): EventForm {
        val linked = measurements.measurements(childId).first().firstOrNull { it.id == measurementId }
        return if (linked == null || linked.date == date(today())) this else copy(measurementId = null)
    }

    fun remove() {
        val id = eventId ?: return
        if (saving) return
        saving = true
        launchChange {
            result = if (events.remove(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val PhotoFactory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<ChildPhotoFormRoute>()
                create(TimelineEventType.CHILD_PHOTO, route.childId, route.eventId, savedState)
            }
        }

        val EventFactory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<EventFormRoute>()
                create(TimelineEventType.OTHER, route.childId, route.eventId, savedState)
            }
        }

        private fun CreationExtras.create(
            type: TimelineEventType,
            childId: String,
            eventId: String?,
            savedState: SavedStateHandle,
        ): EventFormViewModel {
            val app = this[APPLICATION_KEY] as LittleWardrobesApp
            return EventFormViewModel(
                type = type,
                childId = childId,
                eventId = eventId,
                savedState = savedState,
                children = app.container.children,
                events = app.container.timelineEvents,
                measurements = app.container.measurements,
                onPhotosAdded = { PhotoReminderNotification.cancel(app, childId) },
            )
        }
    }
}
