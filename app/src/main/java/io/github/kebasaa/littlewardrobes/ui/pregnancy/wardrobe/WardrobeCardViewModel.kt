package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildDao
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.stillNeededCount
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** What the parents have prepared for one expected baby. */
internal data class BabyWardrobe(
    val baby: ChildEntity,
    /** Tells babies without a name apart, for the label; null if that is not needed. */
    val babyNumber: Int?,
    /** Whether there is anything in it yet. */
    val isStarted: Boolean,
    /** Clothing in all sizes and essentials, the same number as on the button in the wardrobe. */
    val neededCount: Int,
)

/**
 * The wardrobes of the babies that a pregnancy counts now, in their order. Empty if it is closed or
 * completed by a birth (B11). Hiding changes nothing: closing, reopening and changing the number of
 * babies keep every line.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun babyWardrobes(
    pregnancyId: String,
    childDao: ChildDao,
    children: ChildRepository,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
): Flow<List<BabyWardrobe>> =
    combine(childDao.observeExpectedBabies(), children.numbers) { babies, numbers ->
        babies.filter { it.pregnancyId == pregnancyId }.map { it to numbers[it.id] }
    }
        .distinctUntilChanged()
        .flatMapLatest { babies ->
            if (babies.isEmpty()) {
                flowOf(emptyList<BabyWardrobe>())
            } else {
                combine(babies.map { (baby, number) -> babyWardrobe(baby, number, inventory, slots) }) { it.toList() }
            }
        }
        .distinctUntilChanged()

private fun babyWardrobe(
    baby: ChildEntity,
    babyNumber: Int?,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
): Flow<BabyWardrobe> = combine(
    inventory.lines(baby.id, InventoryKind.CLOTHING),
    inventory.lines(baby.id, InventoryKind.ESSENTIAL),
) { clothing, essentials ->
    BabyWardrobe(
        baby = baby,
        babyNumber = babyNumber,
        isStarted = clothing.isNotEmpty() || essentials.isNotEmpty(),
        // Complete lines are in there too, and add nothing.
        neededCount = stillNeededCount(slots.await(), clothing, essentials),
    )
}

internal class WardrobeCardViewModel(
    pregnancyId: String,
    childDao: ChildDao,
    children: ChildRepository,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
) : ViewModel() {
    /** Also empty until everything has been read. */
    val wardrobes: StateFlow<List<BabyWardrobe>> =
        babyWardrobes(pregnancyId, childDao, children, inventory, slots)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    companion object {
        fun factory(pregnancyId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                WardrobeCardViewModel(
                    pregnancyId = pregnancyId,
                    childDao = container.database.childDao(),
                    children = container.children,
                    inventory = container.inventory,
                    slots = container.sizeSlots,
                )
            }
        }
    }
}
