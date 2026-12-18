package io.github.kebasaa.littlewardrobes.ui.growth.sizes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import io.github.kebasaa.littlewardrobes.data.db.SizeOverrideEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeDetails
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.data.repo.isEndedBySizeFrom
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.growth.SizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Records a clothing size or corrects a record (GRO-06). */
class SizeFormViewModel(
    private val childId: String,
    /** Null: a new record. */
    private val recordId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val sizes: ClothingSizeRepository,
    private val sizeStatus: SizeRepository,
    private val slots: Deferred<SizeSlots>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The size is saved, or the record is no longer there. */
        data object Closed : Result

        /** The record was removed here, which the next screen offers to undo. */
        data class Removed(val recordId: String) : Result
    }

    /** What is in the form, and the record as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: ClothingSizeDetails, val original: ClothingSizeDetails?)

    /** What the form shows. [size] is the one chosen out of [slots]. */
    data class State(
        val child: ChildEntity,
        val slots: List<SizeSlot>,
        val size: SizeSlot,
        val date: LocalDate,
        /** The size "set by you" in the wardrobe that ends when this is saved, null for none. */
        val endedSize: SizeSlot?,
    )

    /** [setSize] is the size "set by you" that counts now. */
    private data class Loaded(val child: ChildEntity, val slots: SizeSlots, val setSize: SizeOverrideEntity?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    private var loaded: Loaded? by mutableStateOf(null)

    val isNew: Boolean get() = recordId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val state: State?
        get() {
            val (child, slots, setSize) = loaded ?: return null
            val form = draft?.form ?: return null
            val size = slots[form.sizeKey] ?: return null
            val ended = setSize?.takeIf { isNew && it.isEndedBySizeFrom(form.date) }
            return State(child, slots.all, size, form.date, endedSize = ended?.let { slots[it.sizeKey] })
        }

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val slots = slots.await()
        val child = children.child(childId).first()
        val history = sizes.history(childId).first()
        val edited = history.firstOrNull { it.id == recordId }
        if (child == null || (edited == null && !isNew) || (edited != null && edited.sizeKey !in slots)) {
            result = Result.Closed
            return
        }
        if (draft == null) {
            draft = if (edited == null) {
                // The size the wardrobe opens on now, so that the next larger one is right beside it.
                val size = sizeStatus.startingSize(childId, today())
                Draft(ClothingSizeDetails(today(), size.key), original = null)
            } else {
                Draft(edited.details, original = edited.details)
            }
        }
        loaded = Loaded(child, slots, sizeStatus.currentOverride(childId).first())
    }

    fun changeDate(date: LocalDate) = edit { it.copy(date = date) }

    fun changeSize(size: SizeSlot) = edit { it.copy(sizeKey = size.key) }

    private fun edit(change: (ClothingSizeDetails) -> ClothingSizeDetails) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    /** Does nothing while the date is not possible, which the form says already. */
    fun save() {
        val current = draft ?: return
        val birthDate = (loaded ?: return).child.birthDate
        if (saving || dateProblem(current.form.date, birthDate, today()) != null) return
        saving = true
        launchChange {
            if (recordId == null || current.original == null) {
                sizes.create(childId, current.form)
            } else {
                sizes.update(recordId, before = current.original, after = current.form)
            }
            result = Result.Closed
        }
    }

    fun remove() {
        val id = recordId ?: return
        if (saving) return
        saving = true
        launchChange {
            result = if (sizes.remove(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<SizeFormRoute>()
                SizeFormViewModel(
                    childId = route.childId,
                    recordId = route.recordId,
                    savedState = savedState,
                    children = container.children,
                    sizes = container.clothingSizes,
                    sizeStatus = container.sizeStatus,
                    slots = container.sizeSlots,
                )
            }
        }
    }
}
