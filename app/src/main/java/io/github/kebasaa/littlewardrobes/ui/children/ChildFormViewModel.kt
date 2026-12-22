package io.github.kebasaa.littlewardrobes.ui.children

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
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.children.gestationAtBirth
import io.github.kebasaa.littlewardrobes.domain.pregnancy.PREGNANCY_DAYS
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Later than that after today, a due date is probably a typing error. A little more than a whole pregnancy. */
private const val LATEST_DUE_DATE_DAYS = PREGNANCY_DAYS + 20

/**
 * What is in the form. Only the date of birth and the gender have to be filled in.
 *
 * For a new child, a [birthDate] in the future is the due date (CHD-09), and the form then creates a
 * pregnancy. What a pregnancy has no place for is not shown meanwhile, but stays in here, in case the
 * date is changed back. Today counts as born.
 */
@Serializable
data class ChildForm(
    val name: String = "",
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate? = null,
    val gender: Gender? = null,
    val referenceSex: ReferenceSex = ReferenceSex.BOTH,
    val birth: BirthValues = BirthValues(),
    val photoAssetId: String? = null,
    val sizeSystem: SizeSystem = SizeSystem.EU,
    val fourSeasons: Boolean = false,
    /** The due date of a child born early, if the pregnancy record has none (GRO-07). */
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
    /** The switch for the corrected age; null until the parents touch it, which means on. */
    val correctedAge: Boolean? = null,
) {
    fun isInFuture(today: LocalDate): Boolean = birthDate != null && birthDate.isAfter(today)

    /** Nobody can be expecting a baby for that date yet. Asked about, but never refused. */
    fun isTooFarAhead(today: LocalDate): Boolean = isInFuture(today.plusDays(LATEST_DUE_DATE_DAYS))

    /** The two that have to be filled in are, with a birth that has happened. */
    fun hasRequired(today: LocalDate): Boolean = birthDate != null && !isInFuture(today) && gender != null

    /** The due date cannot be right with this date of birth: [gestationAtBirth] does not take it. */
    val isDueDateWrong: Boolean
        get() = birthDate != null && dueDate != null && gestationAtBirth(birthDate, dueDate) == null

    /** Something was entered that [toPregnancyDetails] leaves out. */
    val hasMoreThanAPregnancy: Boolean
        get() = this != ChildForm(name = name, birthDate = birthDate, gender = gender)

    /** The pregnancy to save if the date is the due date. Its baby has the [gender], if it is known. */
    fun toPregnancyDetails(): PregnancyDetails = PregnancyDetails(
        dueDate = birthDate,
        names = listOf(name.trim().ifEmpty { null }),
        genders = if (gender == null || gender == Gender.NEUTRAL) emptyMap() else mapOf(1 to gender),
    )

    /**
     * The child to save; null as long as something is missing or wrong.
     *
     * @param ownDueDate the form shows [dueDate]: the pregnancy record has none.
     */
    fun toDetails(today: LocalDate, ownDueDate: Boolean = true): ChildDetails? {
        if (birthDate == null || gender == null) return null
        if (!hasRequired(today) || !birth.isValid) return null
        if (ownDueDate && isDueDateWrong) return null
        return ChildDetails(
            birthDate = birthDate,
            gender = gender,
            name = name.trim().ifEmpty { null },
            birthWeightG = birth.weightG,
            birthLengthCm = birth.lengthCm,
            referenceSex = referenceSex,
            photoAssetId = photoAssetId,
            sizeSystem = sizeSystem,
            fourSeasons = fourSeasons,
            dueDate = dueDate,
            correctedAge = correctedAge,
        )
    }
}

class ChildFormViewModel(
    /** Null: a new child. */
    val childId: String?,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val pregnancies: PregnancyRepository,
    /** The photo reminder of an archived child stops. */
    private val onArchived: () -> Unit = {},
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** A child, or a pregnancy if the date was the due date. */
        data class Created(val profile: ProfileKey) : Result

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

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    /** The chosen photo in the form; null for the baby icon. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val picture: StateFlow<MediaAssetEntity?> = snapshotFlow { draft }
        .flatMapLatest { draft ->
            val photo = draft?.form?.photoAssetId
            if (photo == null) flowOf(null) else children.photo(photo)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /**
     * The due date in the record of the pregnancy the child was born from; null without one. It counts in place of
     * the form's own (GRO-07).
     */
    val pregnancyDueDate: StateFlow<LocalDate?> = (childId?.let { children.pregnancyDueDate(it) } ?: flowOf(null))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    init {
        if (childId != null) {
            viewModelScope.launch {
                if (draft == null) load(childId)
                followPhoto(childId)
            }
        } else if (draft == null) {
            draft = Draft(ChildForm(), original = null)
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

    /**
     * While the form is open, a photo of the child's records can become its picture: from here, the parents
     * get to those of the pregnancy. The form then shows it, unless another one was chosen in the form.
     */
    private suspend fun followPhoto(id: String) {
        children.child(id).filterNotNull().map { it.photoAssetId }.distinctUntilChanged().collect { saved ->
            val current = draft ?: return@collect
            val original = current.original ?: return@collect
            if (saved == original.photoAssetId) return@collect
            val isUnchanged = current.form.photoAssetId == original.photoAssetId
            store(
                Draft(
                    form = if (isUnchanged) current.form.copy(photoAssetId = saved) else current.form,
                    original = original.copy(photoAssetId = saved),
                ),
            )
        }
    }

    fun edit(change: (ChildForm) -> ChildForm) {
        draft?.let { store(it.copy(form = change(it.form))) }
    }

    private fun store(new: Draft) {
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    /**
     * @param today as the form shows it, so that just after midnight it still saves what it says:
     *   a birth or a due date.
     */
    fun save(today: LocalDate) {
        val current = draft ?: return
        if (saving) return
        val form = current.form
        if (childId == null && form.isInFuture(today)) {
            finish {
                val pregnancy = pregnancies.create(form.toPregnancyDetails())
                Result.Created(ProfileKey(ProfileKind.PREGNANCY, pregnancy.id))
            }
            return
        }
        val details = form.toDetails(today, ownDueDate = pregnancyDueDate.value == null)
        if (details == null) {
            failedSaves++
            return
        }
        finish {
            if (childId == null || current.original == null) {
                Result.Created(ProfileKey(ProfileKind.CHILD, children.create(details).id))
            } else {
                children.update(childId, before = current.original, after = details)
                Result.Closed
            }
        }
    }

    private fun finish(change: suspend () -> Result) {
        saving = true
        launchChange { result = change() }
    }

    fun archive() {
        val id = childId ?: return
        viewModelScope.launch {
            children.archive(id)
            onArchived()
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
                    pregnancies = app.container.pregnancies,
                    onArchived = { PhotoReminderWorker.schedule(app) },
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
    birth = BirthValues(birthWeightG, birthLengthCm),
    photoAssetId = photoAssetId,
    sizeSystem = sizeSystem,
    fourSeasons = fourSeasons,
    dueDate = dueDate,
    correctedAge = correctedAge,
)

private fun ChildEntity.toDetails(birthDate: LocalDate) = ChildDetails(
    birthDate = birthDate,
    gender = gender,
    name = name,
    birthWeightG = birthWeightG,
    birthLengthCm = birthLengthCm,
    referenceSex = referenceSex,
    photoAssetId = photoAssetId,
    sizeSystem = sizeSystem,
    fourSeasons = fourSeasons,
    dueDate = dueDate,
    correctedAge = correctedAge,
)
