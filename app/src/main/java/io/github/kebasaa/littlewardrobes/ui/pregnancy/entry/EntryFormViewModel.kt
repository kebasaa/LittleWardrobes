package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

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
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyEntryRoute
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

/** Adds an entry to a pregnancy or changes one (PREG-03…PREG-06). */
internal class EntryFormViewModel(
    private val pregnancyId: String,
    /** Null: a new entry. */
    private val entryId: String?,
    private val savedState: SavedStateHandle,
    private val pregnancies: PregnancyRepository,
    /** With which a new entry starts. */
    private val kind: PregnancyEntryKind = PregnancyEntryKind.CHECKUP,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The entry is saved, or it is no longer there. */
        data object Closed : Result

        /** It was removed here, which the next screen offers to undo. */
        data class Removed(val entryId: String) : Result
    }

    /** The form and the entry as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: EntryForm, val original: PregnancyEntryDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    /** For the names of the babies and the due date. Null until everything has been read. */
    var pregnancy: PregnancyProfile? by mutableStateOf(null)
        private set

    val isNew: Boolean get() = entryId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: EntryForm? get() = draft?.form?.takeIf { pregnancy != null }

    /** How often saving has failed: from the first time on the form says what to check. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    private val attachedMedia: Flow<List<LinkedMedia>> =
        if (entryId == null) flowOf(emptyList<LinkedMedia>()) else pregnancies.media(entryId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val addedMedia: Flow<List<MediaAssetEntity>> =
        snapshotFlow { draft?.form?.addedMedia.orEmpty().map { it.assetId }.distinct() }
            .flatMapLatest { pregnancies.addedMedia(it) }

    /** The pictures, videos and reports as they will be once the form is saved. */
    val media: StateFlow<List<GalleryItem>> =
        combine(snapshotFlow { draft?.form }, attachedMedia, addedMedia) { form, attached, added ->
            form?.shownMedia(attached, added).orEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val loaded = pregnancies.pregnancy(pregnancyId).first()
        val edited = if (isNew) null else pregnancies.entries(pregnancyId).first().firstOrNull { it.id == entryId }
        if (loaded == null || (edited == null && !isNew)) {
            result = Result.Closed
            return
        }
        if (draft == null) {
            draft = if (edited == null) {
                Draft(EntryForm(today(), kind = kind), original = null)
            } else {
                // From the form rather than the rows: a number that is only shown rounded must not
                // count as changed.
                edited.details.toForm().let { Draft(it, original = it.details) }
            }
        }
        pregnancy = loaded
    }

    fun edit(change: (EntryForm) -> EntryForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        val current = draft ?: return
        if (saving) return
        if (!current.form.canBeSaved(today())) {
            failedSaves++
            return
        }
        saving = true
        launchChange {
            val details = current.form.details
            val changes = current.form.mediaChanges(attachedMedia.first())
            if (entryId == null || current.original == null) {
                pregnancies.addEntry(pregnancyId, details, changes.attach)
            } else {
                pregnancies.updateEntry(entryId, current.original, details, changes)
            }
            result = Result.Closed
        }
    }

    fun remove() {
        val id = entryId ?: return
        if (saving) return
        saving = true
        launchChange {
            result = if (pregnancies.removeEntry(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<PregnancyEntryRoute>()
                EntryFormViewModel(
                    pregnancyId = route.pregnancyId,
                    entryId = route.entryId,
                    savedState = savedState,
                    pregnancies = container.pregnancies,
                    kind = route.kind?.let(PregnancyEntryKind::valueOf) ?: PregnancyEntryKind.CHECKUP,
                )
            }
        }
    }
}
