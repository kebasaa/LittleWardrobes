package io.github.kebasaa.littlewardrobes.ui.growth.measurements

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
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.MeasurementFormRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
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

/** Adds a measurement or changes one (GRO-02, GRO-03). */
class MeasurementFormViewModel(
    private val childId: String,
    /** Null: a new measurement. */
    private val measurementId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val measurements: MeasurementRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The measurement is saved, or it is no longer there. */
        data object Closed : Result

        /** It was removed here, which the next screen offers to undo. */
        data class Removed(val measurementId: String) : Result
    }

    /** The form and the measurement as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: MeasurementForm, val original: MeasurementDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    /** The child's other measurements, newest first. */
    private var others: List<MeasurementEntity> = emptyList()

    /** Null until everything has been read. */
    var child: ChildEntity? by mutableStateOf(null)
        private set

    val isNew: Boolean get() = measurementId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: MeasurementForm? get() = draft?.form?.takeIf { child != null }

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    private val attachedPhotos: Flow<List<LinkedMedia>> =
        if (measurementId == null) flowOf(emptyList<LinkedMedia>()) else measurements.media(measurementId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val addedPhotos: Flow<List<MediaAssetEntity>> =
        snapshotFlow { draft?.form?.addedPhotos.orEmpty() }.flatMapLatest { measurements.photos(it) }

    /** The photos as they will be once the form is saved. */
    val photos: StateFlow<List<GalleryItem>> =
        combine(snapshotFlow { draft?.form }, attachedPhotos, addedPhotos) { form, attached, added ->
            form?.shownPhotos(attached, added).orEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val all = measurements.measurements(childId).first()
        val edited = all.firstOrNull { it.id == measurementId }
        val loaded = children.child(childId).first()
        if (loaded == null || (edited == null && !isNew)) {
            result = Result.Closed
            return
        }
        others = all.filter { it.id != measurementId }
        if (draft == null) {
            draft = if (edited == null) {
                Draft(MeasurementForm(today()), original = null)
            } else {
                // From the form rather than the row: a number that is only shown rounded must not
                // count as changed.
                edited.details.toForm().let { Draft(it, original = it.details) }
            }
        }
        child = loaded
    }

    fun edit(change: (MeasurementForm) -> MeasurementForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    /** What to ask about the numbers in the form. */
    fun doubts(): Map<Quantity, Doubt> {
        val form = form ?: return emptyMap()
        return doubtsAbout(form.details, others, child?.birthDate, child?.birthWeightG)
    }

    fun save() {
        val current = draft ?: return
        val child = child ?: return
        if (saving) return
        if (!current.form.canBeSaved(child.birthDate, today())) {
            failedSaves++
            return
        }
        saving = true
        launchChange {
            val details = current.form.details
            val photos = current.form.photoChanges(attachedPhotos.first())
            if (measurementId == null || current.original == null) {
                measurements.create(childId, details, photos.attach)
            } else {
                measurements.update(measurementId, current.original, details, photos.attach, photos.detach)
            }
            result = Result.Closed
        }
    }

    fun remove() {
        val id = measurementId ?: return
        if (saving) return
        saving = true
        launchChange {
            result = if (measurements.remove(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<MeasurementFormRoute>()
                MeasurementFormViewModel(
                    childId = route.childId,
                    measurementId = route.measurementId,
                    savedState = savedState,
                    children = container.children,
                    measurements = container.measurements,
                )
            }
        }
    }
}
