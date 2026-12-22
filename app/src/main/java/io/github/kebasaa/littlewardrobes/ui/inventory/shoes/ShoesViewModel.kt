package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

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
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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

/**
 * [lines] are those of the size and season chosen in [overview]; [status] is the shoe size the child wears now,
 * null if it is not known. [isBorn] is false for an expected baby, which has no shoe size of its own.
 */
data class ShoesState(
    val overview: ShoesOverview,
    val lines: List<InventoryLineDetails>,
    val status: ShoeSizeStatus?,
    val isBorn: Boolean,
)

/**
 * The shoes of one child, also of an expected baby (INV-12), by shoe size and season like the clothing.
 *
 * It opens on the shoe size worn now ([ShoeSizeRepository.startingSize]) and then changes only when the parents
 * choose another size, as `ClothingViewModel` does.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShoesViewModel(
    private val childId: String,
    private val savedState: SavedStateHandle,
    private val inventory: InventoryRepository,
    children: ChildRepository,
    private val shoeSizes: ShoeSizeRepository,
    private val sizes: Deferred<ShoeSizes>,
) : ViewModel() {

    private data class Section(val sizeKey: String, val season: Season)

    private val ShoesOverview.section: Section get() = Section(size.key, season)

    private val overview: Flow<ShoesOverview> = combine(
        children.child(childId).filterNotNull(),
        inventory.sections(childId),
        savedState.getStateFlow<Pair<String, String?>?>(SIZE, null).filterNotNull(),
        savedState.getStateFlow(SEASON, Season.YEAR_ROUND),
    ) { child, sections, (openedOn, tapped), chosenSeason ->
        shoesOverview(sizes.await(), child, sections, tapped ?: openedOn, chosenSeason)
    }.distinctUntilChanged().shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    // The lines of a size and season are found by the size key, which tells shoes from clothing.
    private val lines: Flow<Pair<Section, List<InventoryLineDetails>>> = overview
        .map { it.section }
        .distinctUntilChanged()
        .flatMapLatest { section ->
            inventory.clothing(childId, section.sizeKey, section.season).map { section to it }
        }

    private var opening: Job? = null

    /** Null until the view has been opened and everything has been read. */
    val state: StateFlow<ShoesState?> =
        combine(
            overview,
            lines,
            shoeSizes.status(childId),
            children.child(childId).map { it?.birthDate != null }.distinctUntilChanged(),
        ) { overview, (section, lines), status, isBorn ->
            // Right after another size was chosen, the lines are still those of the one before.
            if (section == overview.section) ShoesState(overview, lines, status, isBorn) else null
        }
            .filterNotNull()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The view is shown, for the first time or again, or the shoe size worn now has changed. */
    fun onOpened() {
        opening?.cancel()
        opening = viewModelScope.launch {
            val current = shoeSizes.startingSize(childId).key
            if (shownSize()?.first != current) showSize(openedOn = current, tapped = null)
        }
    }

    fun selectSize(size: ShoeSize) {
        val openedOn = shownSize()?.first ?: return
        showSize(openedOn, tapped = size.key)
    }

    private fun shownSize(): Pair<String, String?>? = savedState.get<Pair<String, String?>>(SIZE)

    private fun showSize(openedOn: String, tapped: String?) {
        savedState[SIZE] = Pair(openedOn, tapped)
    }

    fun selectSeason(season: Season) {
        savedState[SEASON] = season
    }

    fun changeHave(lineId: String, by: Int) = launchChange { inventory.changeHave(lineId, by) }

    fun changeWant(lineId: String, by: Int) = launchChange { inventory.changeWant(lineId, by) }

    companion object {
        /** The size worn when the view was opened, with the one the parents have tapped since. */
        private const val SIZE = "size"
        private const val SEASON = "season"

        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ShoesViewModel(
                    childId = childId,
                    savedState = createSavedStateHandle(),
                    inventory = container.inventory,
                    children = container.children,
                    shoeSizes = container.shoeSizeStatus,
                    sizes = container.shoeSizes,
                )
            }
        }
    }
}
