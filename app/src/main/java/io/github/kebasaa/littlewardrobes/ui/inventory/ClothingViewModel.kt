package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [lines] are those of the size and season chosen in [overview]. */
data class ClothingState(val overview: ClothingOverview, val lines: List<InventoryLineDetails>)

/** The clothing of one child, also of an expected baby. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClothingViewModel(
    private val childId: String,
    private val savedState: SavedStateHandle,
    private val inventory: InventoryRepository,
    children: ChildRepository,
    private val slots: Deferred<SizeSlots>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private data class Section(val sizeKey: String, val season: Season)

    private val ClothingOverview.section: Section get() = Section(size.key, season)

    private val overview: Flow<ClothingOverview> = combine(
        children.child(childId).filterNotNull(),
        inventory.recordedSize(childId),
        inventory.sections(childId),
        savedState.getStateFlow<Pair<String, String?>?>(SIZE, null),
        savedState.getStateFlow(SEASON, Season.YEAR_ROUND),
    ) { child, recordedSize, sections, choice, chosenSeason ->
        // A size recorded after the parents tapped one is the newer wish (GRO-06).
        val chosenSize = choice?.takeIf { (_, recordedThen) -> recordedThen == recordedSize }?.first
        clothingOverview(slots.await(), child, recordedSize, sections, chosenSize, chosenSeason, today())
    }.distinctUntilChanged().shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    private val lines: Flow<Pair<Section, List<InventoryLineDetails>>> = overview
        .map { it.section }
        .distinctUntilChanged()
        .flatMapLatest { section ->
            inventory.clothing(childId, section.sizeKey, section.season).map { section to it }
        }

    /** Null until everything has been read. */
    val state: StateFlow<ClothingState?> =
        combine(overview, lines) { overview, (section, lines) ->
            // Right after another size was chosen, the lines are still those of the one before:
            // wait for the new ones rather than show them under the wrong size.
            if (section == overview.section) ClothingState(overview, lines) else null
        }
            .filterNotNull()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun selectSize(size: SizeSlot) {
        savedState[SIZE] = size.key to state.value?.overview?.recordedSize
    }

    fun selectSeason(season: Season) {
        savedState[SEASON] = season
    }

    fun changeHave(lineId: String, by: Int) = launchChange { inventory.changeHave(lineId, by) }

    fun changeWant(lineId: String, by: Int) = launchChange { inventory.changeWant(lineId, by) }

    companion object {
        /** The size the parents tapped, with the latest recorded size at that moment. */
        private const val SIZE = "size"
        private const val SEASON = "season"

        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ClothingViewModel(
                    childId = childId,
                    savedState = createSavedStateHandle(),
                    inventory = container.inventory,
                    children = container.children,
                    slots = container.sizeSlots,
                )
            }
        }
    }
}

/** Makes a change that is completed even if the parents leave the screen right after the tap. */
internal fun ViewModel.launchChange(change: suspend () -> Unit) {
    viewModelScope.launch { withContext(NonCancellable) { change() } }
}
