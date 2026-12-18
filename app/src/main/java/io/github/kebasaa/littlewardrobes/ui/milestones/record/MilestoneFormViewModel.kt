package io.github.kebasaa.littlewardrobes.ui.milestones.record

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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneDetails
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.milestones.MilestoneFormRoute
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Records a milestone of a child or changes a record (MS-02). */
internal class MilestoneFormViewModel(
    private val childId: String,
    private val definitionKey: String,
    /** Null: a new record. */
    private val recordId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val milestones: MilestoneRepository,
    private val catalogue: Deferred<MilestoneCatalogue>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The record is saved, or it is no longer there. */
        data object Closed : Result

        /** It was removed here, which the next screen offers to undo. */
        data class Removed(val recordId: String) : Result
    }

    /** Whose milestone it is, and which one. */
    data class Subject(val child: ChildEntity, val type: MilestoneType)

    /** The form and the record as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: MilestoneForm, val original: MilestoneDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    /** Null until everything has been read. */
    var subject: Subject? by mutableStateOf(null)
        private set

    val isNew: Boolean get() = recordId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: MilestoneForm? get() = draft?.form?.takeIf { subject != null }

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    /** It is being saved or removed: only once, however often the button is tapped. */
    var isSaving: Boolean by mutableStateOf(false)
        private set

    /** The same milestone of the same child, recorded once more: usually by the other parent. */
    val otherRecords: StateFlow<List<MilestoneRecordEntity>> = milestones.records(childId)
        .map { records -> records.filter { it.definitionKey == definitionKey && it.id != recordId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    private val attachedMedia: Flow<List<LinkedMedia>> =
        if (recordId == null) flowOf(emptyList<LinkedMedia>()) else milestones.media(recordId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val addedMedia: Flow<List<MediaAssetEntity>> =
        snapshotFlow { draft?.form?.addedMedia.orEmpty() }.flatMapLatest { milestones.addedMedia(it) }

    /** The photos and videos as they will be once the form is saved. */
    val media: StateFlow<List<GalleryItem>> =
        combine(snapshotFlow { draft?.form }, attachedMedia, addedMedia) { form, attached, added ->
            form?.shownMedia(attached, added).orEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val child = children.child(childId).first()
        val edited = if (isNew) null else milestones.records(childId).first().firstOrNull { it.id == recordId }
        if (child == null || (edited == null && !isNew)) {
            result = Result.Closed
            return
        }
        val type = milestoneType(definitionKey, catalogue.await(), milestones.ownMilestones.first())
        if (draft == null) {
            val original = edited?.details
            draft = Draft(form = original?.toForm(today()) ?: MilestoneForm(today()), original = original)
        }
        subject = Subject(child, type)
    }

    fun edit(change: (MilestoneForm) -> MilestoneForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        val current = draft ?: return
        val child = subject?.child ?: return
        if (isSaving) return
        if (!current.form.canBeSaved(child.birthDate, today())) {
            failedSaves++
            return
        }
        isSaving = true
        launchChange {
            val details = current.form.details
            val changes = current.form.mediaChanges(attachedMedia.first())
            if (recordId == null || current.original == null) {
                milestones.record(childId, definitionKey, details, changes.attach)
            } else {
                milestones.update(recordId, current.original, details, changes.attach, changes.detach)
            }
            result = Result.Closed
        }
    }

    fun remove() {
        val id = recordId ?: return
        if (isSaving) return
        isSaving = true
        launchChange {
            result = if (milestones.remove(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<MilestoneFormRoute>()
                MilestoneFormViewModel(
                    childId = route.childId,
                    definitionKey = route.definitionKey,
                    recordId = route.recordId,
                    savedState = savedState,
                    children = container.children,
                    milestones = container.milestones,
                    catalogue = container.milestoneCatalogue,
                )
            }
        }
    }
}
