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
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonLines
import io.github.kebasaa.littlewardrobes.ui.inventory.components.isSouthern
import io.github.kebasaa.littlewardrobes.ui.inventory.components.linesBySeason
import io.github.kebasaa.littlewardrobes.ui.inventory.components.runningSeason
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * [seasons] are those with shoes in the size chosen in [overview]; [status] is the shoe size the child wears now,
 * null if it is not known. [isBorn] is false for an expected baby, which has no shoe size of its own.
 */
data class ShoesState(
    val overview: ShoesOverview,
    val seasons: List<SeasonLines>,
    val status: ShoeSizeStatus?,
    val isBorn: Boolean,
)

/**
 * The shoes of one child, also of an expected baby (INV-12), by shoe size and season like the clothing.
 *
 * It opens on the shoe size worn now ([ShoeSizeRepository.startingSize]) and then changes only when the parents
 * choose another size, as `ClothingViewModel` does.
 */
class ShoesViewModel(
    private val childId: String,
    private val savedState: SavedStateHandle,
    private val inventory: InventoryRepository,
    children: ChildRepository,
    private val shoeSizes: ShoeSizeRepository,
    private val sizes: Deferred<ShoeSizes>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private val overview: Flow<ShoesOverview> = combine(
        children.child(childId).filterNotNull(),
        inventory.sections(childId),
        savedState.getStateFlow<Pair<String, String?>?>(SIZE, null).filterNotNull(),
    ) { child, sections, (openedOn, tapped) ->
        shoesOverview(sizes.await(), child, sections, tapped ?: openedOn)
    }.distinctUntilChanged()

    private var opening: Job? = null

    /** Null until the view has been opened and everything has been read. */
    val state: StateFlow<ShoesState?> =
        combine(
            overview,
            inventory.lines(childId, InventoryKind.SHOES),
            shoeSizes.status(childId),
            children.child(childId).map { it?.birthDate != null }.distinctUntilChanged(),
        ) { overview, lines, status, isBorn ->
            val running = runningSeason(today(), overview.fourSeasons, isSouthern(Locale.getDefault().country))
            val shown = linesBySeason(lines.filter { it.line.sizeKey == overview.size.key }, running)
            ShoesState(overview, shown, status, isBorn)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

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

    fun changeHave(lineId: String, by: Int) = launchChange { inventory.changeHave(lineId, by) }

    fun changeWant(lineId: String, by: Int) = launchChange { inventory.changeWant(lineId, by) }

    companion object {
        /** The size worn when the view was opened, with the one the parents have tapped since. */
        private const val SIZE = "size"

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
