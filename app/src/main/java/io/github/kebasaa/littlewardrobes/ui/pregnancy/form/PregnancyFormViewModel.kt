package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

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
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyFormRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Adds a pregnancy or changes one (PREG-01). */
internal class PregnancyFormViewModel(
    /** Null: a new pregnancy. */
    private val pregnancyId: String?,
    private val savedState: SavedStateHandle,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        data class Created(val pregnancyId: String) : Result

        /** The changes are saved, or the pregnancy is no longer there. */
        data object Closed : Result
    }

    /** The form and the pregnancy as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: PregnancyForm, val original: PregnancyDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    /** Null until everything has been read. */
    var status: PregnancyStatus? by mutableStateOf(null)
        private set

    /** After a birth, if a baby was set aside: its birth can still be entered. */
    var canEnterBirth: Boolean by mutableStateOf(false)
        private set

    val isNew: Boolean get() = pregnancyId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: PregnancyForm? get() = draft?.form?.takeIf { status != null }

    /** A baby that was counted when the form was opened is set aside now. */
    val hasSetAside: Boolean
        get() = draft?.let { it.original != null && !it.form.babies.containsAll(it.original.babyNumbers) } ?: false

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val edited = pregnancyId?.let { pregnancies.pregnancy(it).first() }
        if (edited == null && !isNew) {
            result = Result.Closed
            return
        }
        if (draft == null) {
            draft = if (edited == null) {
                Draft(PregnancyForm(), original = null)
            } else {
                // From the form rather than the row: what the form leaves out must not count as changed.
                edited.details.toForm().let { Draft(it, original = it.details) }
            }
        }
        status = edited?.pregnancy?.status ?: PregnancyStatus.ONGOING
        canEnterBirth = status == PregnancyStatus.BORN && edited?.unborn?.isNotEmpty() == true
    }

    fun edit(change: (PregnancyForm) -> PregnancyForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        val current = draft ?: return
        if (saving) return
        saving = true
        launchChange {
            val details = current.form.details
            result = if (pregnancyId == null || current.original == null) {
                Result.Created(pregnancies.create(details).id)
            } else {
                pregnancies.update(pregnancyId, current.original, details)
                Result.Closed
            }
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                val route = savedState.toRoute<PregnancyFormRoute>()
                PregnancyFormViewModel(route.pregnancyId, savedState, container.pregnancies)
            }
        }
    }
}
