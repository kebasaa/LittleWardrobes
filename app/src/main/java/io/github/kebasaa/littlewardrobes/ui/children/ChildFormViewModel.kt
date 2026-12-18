package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.runtime.getValue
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
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What is in the form. Only the date of birth and the gender have to be filled in. */
@Serializable
data class ChildForm(
    val name: String = "",
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate? = null,
    val gender: Gender? = null,
    val referenceSex: ReferenceSex = ReferenceSex.BOTH,
    /** In grams, as typed. */
    val birthWeight: String = "",
    val photoAssetId: String? = null,
    val sizeSystem: SizeSystem = SizeSystem.EU,
    val fourSeasons: Boolean = false,
) {
    fun isBirthDateValid(today: LocalDate): Boolean = birthDate != null && !birthDate.isAfter(today)

    /** Only catches typing errors, such as kilograms. */
    val isBirthWeightValid: Boolean get() = birthWeight.isBlank() || birthWeight.trim().toIntOrNull() in 200..9_999

    /** What to save; null as long as something is missing or wrong. */
    fun toDetails(today: LocalDate): ChildDetails? {
        if (birthDate == null || gender == null) return null
        if (!isBirthDateValid(today) || !isBirthWeightValid) return null
        return ChildDetails(
            birthDate = birthDate,
            gender = gender,
            name = name.trim().ifEmpty { null },
            birthWeightG = birthWeight.trim().toIntOrNull(),
            referenceSex = referenceSex,
            photoAssetId = photoAssetId,
            sizeSystem = sizeSystem,
            fourSeasons = fourSeasons,
        )
    }
}

class ChildFormViewModel(
    /** Null: a new child. */
    private val childId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        data class Created(val childId: String) : Result

        /** The changes are saved, the child is archived, or it is no longer there. */
        data object Closed : Result
    }

    /** The form and the child as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: ChildForm, val original: ChildDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    val isNew: Boolean get() = childId == null

    /** Null until the child has been read. Survives a rotation and the end of the process. */
    val form: ChildForm? get() = draft?.form

    /** Set by the first attempt to save: from then on the form says what is missing. */
    var showErrors: Boolean by mutableStateOf(false)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    /** The picture in the form: the chosen photo, else the child's newest picture. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val picture: StateFlow<MediaAssetEntity?> = snapshotFlow { draft }
        .flatMapLatest { draft ->
            val photo = draft?.form?.photoAssetId
            when {
                photo != null -> children.photo(photo)
                // While the stored child still has a fixed photo, its newest picture is not known.
                childId != null && draft?.original?.photoAssetId == null -> children.picture(childId)
                else -> flowOf(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    init {
        if (draft == null) {
            if (childId == null) {
                draft = Draft(ChildForm(), original = null)
            } else {
                viewModelScope.launch { load(childId) }
            }
        }
    }

    private suspend fun load(id: String) {
        val child = children.child(id).first()
        val birthDate = child?.birthDate
        if (child == null || birthDate == null) {
            result = Result.Closed
        } else {
            draft = Draft(child.toForm(), original = child.toDetails(birthDate))
        }
    }

    fun edit(change: (ChildForm) -> ChildForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        val current = draft ?: return
        if (saving) return
        val details = current.form.toDetails(today())
        if (details == null) {
            showErrors = true
            return
        }
        saving = true
        viewModelScope.launch {
            result = if (childId == null || current.original == null) {
                Result.Created(children.create(details).id)
            } else {
                children.update(childId, before = current.original, after = details)
                Result.Closed
            }
        }
    }

    fun archive() {
        val id = childId ?: return
        viewModelScope.launch {
            children.archive(id)
            result = Result.Closed
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                val savedState = createSavedStateHandle()
                ChildFormViewModel(
                    childId = savedState.toRoute<ChildFormRoute>().childId,
                    savedState = savedState,
                    children = app.container.children,
                )
            }
        }
    }
}

private fun ChildEntity.toForm() = ChildForm(
    name = name.orEmpty(),
    birthDate = birthDate,
    gender = gender,
    referenceSex = referenceSex,
    birthWeight = birthWeightG?.toString().orEmpty(),
    photoAssetId = photoAssetId,
    sizeSystem = sizeSystem,
    fourSeasons = fourSeasons,
)

private fun ChildEntity.toDetails(birthDate: LocalDate) = ChildDetails(
    birthDate = birthDate,
    gender = gender,
    name = name,
    birthWeightG = birthWeightG,
    referenceSex = referenceSex,
    photoAssetId = photoAssetId,
    sizeSystem = sizeSystem,
    fourSeasons = fourSeasons,
)
