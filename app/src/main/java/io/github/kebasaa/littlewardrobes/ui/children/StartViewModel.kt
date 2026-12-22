package io.github.kebasaa.littlewardrobes.ui.children

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.data.repo.count
import io.github.kebasaa.littlewardrobes.domain.prediction.shortfallsIn
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the card of a profile on the start screen says besides who it is. */
sealed interface ProfileSummary {
    /**
     * @property today the day for which [status] was calculated.
     * @property neededNow how many pieces of clothing are still to get in the size in use now.
     * @property hasClothesNow whether there is anything in the wardrobe in that size, wanted or there already.
     */
    data class OfChild(
        val today: LocalDate,
        val status: SizeStatus?,
        val neededNow: Int,
        val hasClothesNow: Boolean,
    ) : ProfileSummary

    /** @property next the next check-up or ultrasound that the parents have entered, if there is one. */
    data class OfPregnancy(val next: NextVisit?) : ProfileSummary
}

data class NextVisit(val date: LocalDate, val isUltrasound: Boolean)

/** The first check-up or ultrasound from [today] on. */
internal fun nextVisit(entries: List<PregnancyEntry>, today: LocalDate): NextVisit? =
    entries.map { it.details }
        .filter { it.kind == PregnancyEntryKind.CHECKUP || it.kind == PregnancyEntryKind.ULTRASOUND }
        .filterNot { it.date.isBefore(today) }
        .minByOrNull { it.date }
        ?.let { NextVisit(it.date, isUltrasound = it.kind == PregnancyEntryKind.ULTRASOUND) }

/** The cards of the start screen: the sizes of each child, and what comes next in each pregnancy. */
@OptIn(ExperimentalCoroutinesApi::class)
class StartViewModel(
    profiles: ProfileRepository,
    private val sizes: SizeRepository,
    private val inventory: InventoryRepository,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {

    private val day = MutableStateFlow(LocalDate.now())

    /** By `ProfileKey.id`. Null until everything has been read, so that the cards do not grow under the finger. */
    val summaries: StateFlow<Map<String, ProfileSummary>?> = combine(
        profiles.state.map { state -> state.profiles.map { it.key } }.distinctUntilChanged(),
        day,
    ) { keys, today -> keys to today }
        .flatMapLatest { (keys, today) -> summariesOf(keys, today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The screen is shown on [today]: the app can stay open for days. */
    fun onShown(today: LocalDate) {
        day.value = today
    }

    private fun summariesOf(keys: List<ProfileKey>, today: LocalDate): Flow<Map<String, ProfileSummary>> {
        if (keys.isEmpty()) return flowOf(emptyMap())
        val each: List<Flow<Pair<String, ProfileSummary>>> = keys.map { key ->
            when (key.kind) {
                ProfileKind.CHILD -> ofChild(key.id, today)
                ProfileKind.PREGNANCY -> ofPregnancy(key.id, today)
            }.map { key.id to it }
        }
        return combine(each) { it.toMap() }
    }

    private fun ofChild(childId: String, today: LocalDate): Flow<ProfileSummary> = combine(
        sizes.status(childId, today),
        inventory.lines(childId, InventoryKind.CLOTHING),
    ) { status, lines ->
        val size = status?.current?.key
        ProfileSummary.OfChild(
            today = today,
            status = status,
            neededNow = size?.let { key -> shortfallsIn(key, lines.map { it.count }) }.orEmpty().sumOf { it.missing },
            hasClothesNow = size != null && lines.any { it.line.sizeKey == size },
        )
    }

    private fun ofPregnancy(pregnancyId: String, today: LocalDate): Flow<ProfileSummary> =
        pregnancies.entries(pregnancyId).map { ProfileSummary.OfPregnancy(nextVisit(it, today)) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                StartViewModel(
                    profiles = container.profiles,
                    sizes = container.sizeStatus,
                    inventory = container.inventory,
                    pregnancies = container.pregnancies,
                )
            }
        }
    }
}
