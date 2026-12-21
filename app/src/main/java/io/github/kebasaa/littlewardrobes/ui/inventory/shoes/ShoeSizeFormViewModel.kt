package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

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
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeDetails
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Sets the shoe size a child wears, or corrects one that was set (INV-14). */
class ShoeSizeFormViewModel(
    private val childId: String,
    /** Null: a new record. */
    private val recordId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val shoeSizes: ShoeSizeRepository,
    private val sizes: Deferred<ShoeSizes>,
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
    private data class Draft(val form: ShoeSizeDetails, val original: ShoeSizeDetails?)

    /** What the form shows. [size] is the one chosen out of [sizes]. */
    data class State(val child: ChildEntity, val sizes: List<ShoeSize>, val size: ShoeSize, val date: LocalDate)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    private var loaded: Pair<ChildEntity, ShoeSizes>? by mutableStateOf(null)

    val isNew: Boolean get() = recordId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val state: State?
        get() {
            val (child, all) = loaded ?: return null
            val form = draft?.form ?: return null
            val size = all[form.sizeKey] ?: return null
            return State(child, all.all, size, form.date)
        }

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val all = sizes.await()
        val child = children.child(childId).first()
        val edited = shoeSizes.history(childId).first().firstOrNull { it.id == recordId }
        val isGone = (edited == null && !isNew) || (edited != null && edited.sizeKey !in all)
        if (child == null || all.all.isEmpty() || isGone) {
            result = Result.Closed
            return
        }
        if (draft == null) {
            draft = if (edited == null) {
                // The size worn now, so that the next larger one is right beside it.
                Draft(ShoeSizeDetails(today(), shoeSizes.startingSize(childId).key), original = null)
            } else {
                Draft(edited.details, original = edited.details)
            }
        }
        loaded = child to all
    }

    fun changeDate(date: LocalDate) = edit { it.copy(date = date) }

    fun changeSize(size: ShoeSize) = edit { it.copy(sizeKey = size.key) }

    private fun edit(change: (ShoeSizeDetails) -> ShoeSizeDetails) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    /** Does nothing while the date is not possible, which the form says already. */
    fun save() {
        val current = draft ?: return
        val birthDate = (loaded ?: return).first.birthDate
        if (saving || dateProblem(current.form.date, birthDate, today()) != null) return
        saving = true
        launchChange {
            if (recordId == null || current.original == null) {
                shoeSizes.create(childId, current.form)
            } else {
                shoeSizes.update(recordId, before = current.original, after = current.form)
            }
            result = Result.Closed
        }
    }

    fun remove() {
        val id = recordId ?: return
        if (saving) return
        saving = true
        launchChange {
            result = if (shoeSizes.remove(id)) Result.Removed(id) else Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<ShoeSizeFormRoute>()
                ShoeSizeFormViewModel(
                    childId = route.childId,
                    recordId = route.recordId,
                    savedState = savedState,
                    children = container.children,
                    shoeSizes = container.shoeSizeStatus,
                    sizes = container.shoeSizes,
                )
            }
        }
    }
}
