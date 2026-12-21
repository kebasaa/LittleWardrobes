package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.CatalogueRepository
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogue
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

data class AddItemsState(
    val child: ChildEntity,
    /** Tells children without a name apart, for the label; null if that is not needed. */
    val childNumber: Int?,
    /** A clothing size or a shoe size; null for essentials. */
    val size: InventorySize?,
    val choices: List<CategoryChoices>,
    /**
     * The items that are selected now or were since the screen was opened. They stay in the list
     * even if they are not typical: an item must not go away under the finger when it is unticked.
     */
    val shownIds: Set<String>,
)

/**
 * What can be added to [place] for one child, also for an expected baby: for the catalogue and for
 * the form for an own item.
 */
class AddItemsViewModel(
    private val childId: String,
    val place: InventoryPlace,
    children: ChildRepository,
    private val repository: CatalogueRepository,
    private val catalogue: Deferred<InventoryCatalogue>,
    private val slots: Deferred<SizeSlots>,
    private val shoeSizes: Deferred<ShoeSizes>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private data class Selection(val now: Set<String>, val shown: Set<String>)

    /** Null until everything has been read. */
    val state: StateFlow<AddItemsState?> = combine(
        children.child(childId).filterNotNull(),
        children.numbers,
        repository.categories(childId, place.kind),
        repository.items(childId),
        repository.selectedItems(childId, place)
            .runningFold(Selection(emptySet(), emptySet())) { before, now -> Selection(now, before.shown + now) }
            .drop(1), // The empty start, before the database has answered.
    ) { child, numbers, categories, items, selection ->
        AddItemsState(
            child = child,
            childNumber = numbers[child.id],
            size = place.sizeKey?.let { slots.await()[it] ?: shoeSizes.await()[it] },
            choices = catalogueChoices(
                childId = childId,
                catalogue = catalogue.await(),
                place = place,
                ageMonths = ageMonths(child),
                categories = categories,
                items = items,
                selectedIds = selection.now,
            ),
            shownIds = selection.shown,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    private fun ageMonths(child: ChildEntity): Int {
        val now = today()
        val birthDate = child.birthDate
        return if (birthDate == null || birthDate.isAfter(now)) 0 else completedMonths(birthDate, now)
    }

    /** Adds an item, with the suggested number wanted if there is one (INV-05). */
    fun add(item: ItemChoice) = launchChange {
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
    fun saveOwnItem(itemId: String?, name: String, category: ItemCategory, illustration: String) {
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
        fun factory(childId: String, place: InventoryPlace): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                AddItemsViewModel(
                    childId = childId,
                    place = place,
                    children = container.children,
                    repository = container.catalogue,
                    catalogue = container.inventoryCatalogue,
                    slots = container.sizeSlots,
                    shoeSizes = container.shoeSizes,
                )
            }
        }
    }
}
