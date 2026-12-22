package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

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
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.CatalogueRepository
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogue
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeScale
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AddItemsState(
    /** Where the items go, for which [choices] are. */
    val place: InventoryPlace,
    val child: ChildEntity,
    /** Tells children without a name apart, for the label; null if that is not needed. */
    val childNumber: Int?,
    /** A clothing size or a shoe size; null for essentials. */
    val size: InventorySize?,
    /** The sizes and seasons to choose from; none for essentials. */
    val sizes: List<InventorySize>,
    val seasons: List<Season>,
    val choices: List<CategoryChoices>,
    /**
     * The items that are selected now or were since the screen was opened. They stay in the list
     * even if they are not typical: an item must not go away under the finger when it is unticked.
     */
    val shownIds: Set<String>,
)

/** Shown only with the four-season view or if they were asked for (SEA-02). */
private val FOUR_SEASONS_ONLY = setOf(Season.SPRING, Season.AUTUMN)

/**
 * What can be added for one child, also for an expected baby: for the catalogue and for the form for an own item. It
 * starts with [firstPlace]; in the catalogue the parents can choose another size, season or kind.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddItemsViewModel(
    private val childId: String,
    firstPlace: InventoryPlace,
    private val savedState: SavedStateHandle,
    private val children: ChildRepository,
    private val repository: CatalogueRepository,
    private val catalogue: Deferred<InventoryCatalogue>,
    private val slots: Deferred<SizeSlots>,
    private val shoeSizes: Deferred<ShoeSizes>,
    private val sizeStatus: SizeRepository,
    private val shoeSizeStatus: ShoeSizeRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private data class Selection(val now: Set<String>, val shown: Set<String>)

    private val place: Flow<InventoryPlace> =
        savedState.getStateFlow(PLACE, Pair(firstPlace.sizeKey, firstPlace.season?.name))
            .map { (sizeKey, season) -> InventoryPlace(sizeKey, season?.let(Season::valueOf)) }

    /** Null until everything has been read. */
    val state: StateFlow<AddItemsState?> = place.flatMapLatest { stateAt(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    private fun stateAt(place: InventoryPlace): Flow<AddItemsState> = combine(
        combine(children.child(childId).filterNotNull(), children.ageBasis(childId)) { child, basis -> child to basis },
        children.numbers,
        repository.categories(childId, place.kind),
        repository.items(childId),
        repository.selectedItems(childId, place)
            .runningFold(Selection(emptySet(), emptySet())) { before, now -> Selection(now, before.shown + now) }
            .drop(1), // The empty start, before the database has answered.
    ) { (child, basis), numbers, categories, items, selection ->
        val scale: SizeScale? = when (place.kind) {
            InventoryKind.CLOTHING -> slots.await()
            InventoryKind.SHOES -> shoeSizes.await()
            InventoryKind.ESSENTIAL -> null
        }
        AddItemsState(
            place = place,
            child = child,
            childNumber = numbers[child.id],
            size = place.sizeKey?.let { scale?.get(it) },
            sizes = scale?.all.orEmpty(),
            seasons = if (scale == null) {
                emptyList()
            } else {
                Season.entries.filter { child.fourSeasons || it !in FOUR_SEASONS_ONLY || it == place.season }
            },
            choices = catalogueChoices(
                childId = childId,
                catalogue = catalogue.await(),
                place = place,
                // The corrected age of a child born early, as for its clothing size; 0 before the due date.
                ageMonths = basis?.completedMonthsOn(today()) ?: 0,
                categories = categories,
                items = items,
                selectedIds = selection.now,
            ),
            shownIds = selection.shown,
        )
    }

    /** The clothes or shoes start with the size in use now, for all year. */
    fun showKind(kind: InventoryKind) {
        viewModelScope.launch {
            val sizeKey = when (kind) {
                InventoryKind.CLOTHING -> sizeStatus.startingSize(childId, today()).key
                InventoryKind.SHOES -> shoeSizeStatus.startingSize(childId).key
                InventoryKind.ESSENTIAL -> null
            }
            show(InventoryPlace(sizeKey, if (sizeKey == null) null else Season.YEAR_ROUND))
        }
    }

    fun show(place: InventoryPlace) {
        savedState[PLACE] = Pair(place.sizeKey, place.season?.name)
    }

    /** Adds an item to [place], with the suggested number wanted if there is one (INV-05). */
    fun add(item: ItemChoice, place: InventoryPlace) = launchChange {
        val builtIn = item.builtIn
        if (builtIn == null) {
            repository.addOwn(item.id, place)
        } else {
            val want = catalogue.await().suggestedCount(builtIn.key, place.sizeKey, place.season)
            repository.addBuiltIn(childId, builtIn, place, want = want ?: 0)
        }
    }

    /** Set when [saveOwnItem] is done. */
    var isSaved: Boolean by mutableStateOf(false)
        private set

    private var saving = false

    /** @param itemId the item to change; null adds a new one to [place]. */
    fun saveOwnItem(
        itemId: String?,
        name: String,
        category: ItemCategory,
        illustration: String,
        place: InventoryPlace,
    ) {
        if (saving) return
        saving = true
        launchChange {
            if (itemId == null) {
                repository.createItem(childId, name, category, illustration, place)
            } else {
                repository.changeOwnItem(itemId, name, category, illustration, place.kind)
            }
            isSaved = true
        }
    }

    companion object {
        /** The key of the size and the name of the season. */
        private const val PLACE = "place"

        fun factory(childId: String, place: InventoryPlace): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                AddItemsViewModel(
                    childId = childId,
                    firstPlace = place,
                    savedState = createSavedStateHandle(),
                    children = container.children,
                    repository = container.catalogue,
                    catalogue = container.inventoryCatalogue,
                    slots = container.sizeSlots,
                    shoeSizes = container.shoeSizes,
                    sizeStatus = container.sizeStatus,
                    shoeSizeStatus = container.shoeSizeStatus,
                )
            }
        }
    }
}
