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
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [seasons] are those with clothes in the size chosen in [overview], what is worn now first. */
data class ClothingState(val overview: ClothingOverview, val seasons: List<SeasonLines>)

/**
 * The clothing of one child, also of an expected baby.
 *
 * It opens on the size in use now ([SizeRepository.startingSize]) and then changes only when the parents
 * choose another size: not while they are using it, for example when a sync or a new measurement changes the
 * estimate. The next time it is opened, the size they tapped is still there, unless another size is in use by
 * then (PRED-03).
 */
class ClothingViewModel(
    private val childId: String,
    private val savedState: SavedStateHandle,
    private val inventory: InventoryRepository,
    children: ChildRepository,
    private val sizes: SizeRepository,
    private val slots: Deferred<SizeSlots>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private val overview: Flow<ClothingOverview> = combine(
        children.child(childId).filterNotNull(),
        inventory.sections(childId),
        savedState.getStateFlow<Pair<String, String?>?>(SIZE, null).filterNotNull(),
    ) { child, sections, (openedOn, tapped) ->
        clothingOverview(slots.await(), child, sections, tapped ?: openedOn)
    }.distinctUntilChanged()

    private var opening: Job? = null

    /** Null until the view has been opened and everything has been read. */
    val state: StateFlow<ClothingState?> =
        combine(overview, inventory.lines(childId, InventoryKind.CLOTHING)) { overview, lines ->
            val running = runningSeason(today(), overview.fourSeasons, isSouthern(Locale.getDefault().country))
            ClothingState(overview, linesBySeason(lines.filter { it.line.sizeKey == overview.size.key }, running))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The view is shown, for the first time or again, or the parents have set the size in use now. */
    fun onOpened() {
        opening?.cancel()
        opening = viewModelScope.launch {
            val current = sizes.startingSize(childId, today()).key
            if (shownSize()?.first != current) showSize(openedOn = current, tapped = null)
        }
    }

    fun selectSize(size: SizeSlot) {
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
        /** The size in use when the view was opened, with the one the parents have tapped since. */
        private const val SIZE = "size"

        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ClothingViewModel(
                    childId = childId,
                    savedState = createSavedStateHandle(),
                    inventory = container.inventory,
                    children = container.children,
                    sizes = container.sizeStatus,
                    slots = container.sizeSlots,
                )
            }
        }
    }
}
