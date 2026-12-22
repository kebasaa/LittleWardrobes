package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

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
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.domain.children.gestationAtBirth
import io.github.kebasaa.littlewardrobes.domain.pregnancy.gestationalAgeOn
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Twins are born within this time, also if weeks lie between the two. */
private const val DAYS_BETWEEN_TWINS = 120L

/** A baby of a recorded pregnancy that the child may be. */
internal data class LinkChoice(
    val pregnancy: PregnancyProfile,
    val number: Int,
    /** One more child of a pregnancy whose babies are all born. */
    val isAnotherChild: Boolean,
)

/** Whether a child born on [birthDate] can be from this pregnancy. Others are not offered. */
internal fun PregnancyEntity.canBeOf(birthDate: LocalDate): Boolean {
    if (dueDate != null && gestationalAgeOn(dueDate, birthDate) == null) return false
    if (status != PregnancyStatus.BORN || endDate == null) return true
    return abs(ChronoUnit.DAYS.between(endDate, birthDate)) <= DAYS_BETWEEN_TWINS
}

/** The babies of [pregnancies] that a child born on [birthDate] may be. */
internal fun linkChoices(pregnancies: List<PregnancyProfile>, birthDate: LocalDate): List<LinkChoice> =
    pregnancies.filter { it.pregnancy.canBeOf(birthDate) }.flatMap { profile ->
        // Also after a twin that only another phone still has: the number of babies counts it.
        val next = maxOf(profile.babyNumbers.maxOrNull() ?: 0, profile.pregnancy.babyCount) + 1
        when {
            profile.unborn.isNotEmpty() ->
                profile.unborn.map { LinkChoice(profile, it.number, isAnotherChild = false) }
            next <= PregnancyRepository.MAX_BABIES -> listOf(LinkChoice(profile, next, isAnotherChild = true))
            else -> emptyList()
        }
    }

/** @property pregnancyId null for a new record. Otherwise the child is its baby [number]. */
@Serializable
internal data class LinkForm(
    val pregnancyId: String? = null,
    val number: Int = 1,
    /** Only for a new record. */
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
)

/** Gives a child who already has a profile its pregnancy (PREG-08). */
internal class LinkPregnancyViewModel(
    private val childId: String,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        data class Linked(val pregnancyId: String) : Result

        /** The child has a pregnancy already, or one of the two is no longer there. */
        data object Closed : Result
    }

    /** What can be chosen, as it was when the form was opened. */
    data class Offer(val birthDate: LocalDate, val choices: List<LinkChoice>)

    /** Null until everything has been read. */
    var offer: Offer? by mutableStateOf(null)
        private set

    /** Survives a rotation and the end of the process. */
    var form: LinkForm by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<LinkForm>(it) } ?: LinkForm(),
    )
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val child = children.child(childId).first()
        val birthDate = child?.birthDate
        if (birthDate == null) {
            result = Result.Closed
        } else {
            // The one from the child's profile, for the corrected age, unless it cannot be right.
            if (savedState.get<String>(DRAFT) == null && gestationAtBirth(birthDate, child.dueDate) != null) {
                form = form.copy(dueDate = child.dueDate)
            }
            val recorded = pregnancies.ongoing.first() + pregnancies.notOngoing.first()
            offer = Offer(birthDate, linkChoices(recorded, birthDate))
        }
    }

    fun edit(change: (LinkForm) -> LinkForm) {
        val new = change(form)
        form = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        if (saving) return
        saving = true
        val (pregnancyId, number, dueDate) = form
        launchChange {
            val linkedId = if (pregnancyId == null) {
                pregnancies.createFor(childId, dueDate)?.id
            } else {
                pregnancyId.takeIf { pregnancies.link(childId, it, number) }
            }
            result = if (linkedId == null) Result.Closed else Result.Linked(linkedId)
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                LinkPregnancyViewModel(
                    childId = savedState.toRoute<LinkPregnancyRoute>().childId,
                    savedState = savedState,
                    children = container.children,
                    pregnancies = container.pregnancies,
                )
            }
        }
    }
}
