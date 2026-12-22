package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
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
    /** Clothing and shoes in all sizes and essentials, the same number as on the button in the wardrobe. */
    val neededCount: Int,
) {
    /** Its birth has not been entered with that of the others. */
    val isLeftOut: Boolean get() = baby.archivedAt != null
}

/** The number for the label of a baby. One that was left out has no other profiles to be numbered with. */
internal fun Map<String, Int>.numberOf(baby: ChildEntity): Int? =
    this[baby.id] ?: baby.babyIndex.takeIf { baby.archivedAt != null }

/**
 * The wardrobes of the babies that a pregnancy counts now, in their order. Empty if it is closed (B11). If it is
 * completed by a birth, those that were started for a baby whose birth was not entered with it, e.g. the other twin.
 * Hiding changes nothing: closing, reopening and changing the number of babies keep every line.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun babyWardrobes(
    pregnancyId: String,
    pregnancies: PregnancyRepository,
    children: ChildRepository,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
): Flow<List<BabyWardrobe>> =
    combine(pregnancies.babiesWithWardrobe, children.numbers) { babies, numbers ->
        babies.filter { it.pregnancyId == pregnancyId }.map { it to numbers.numberOf(it) }
    }
        .distinctUntilChanged()
        .flatMapLatest { babies ->
            if (babies.isEmpty()) {
                flowOf(emptyList<BabyWardrobe>())
            } else {
                combine(
                    babies.map { (baby, number) -> babyWardrobe(baby, number, inventory, slots, shoeSizes) },
                ) { all -> all.filter { it.isStarted || !it.isLeftOut } }
            }
        }
        .distinctUntilChanged()

private fun babyWardrobe(
    baby: ChildEntity,
    babyNumber: Int?,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
): Flow<BabyWardrobe> = combine(
    inventory.lines(baby.id, InventoryKind.CLOTHING),
    inventory.lines(baby.id, InventoryKind.SHOES),
    inventory.lines(baby.id, InventoryKind.ESSENTIAL),
) { clothing, shoes, essentials ->
    BabyWardrobe(
        baby = baby,
        babyNumber = babyNumber,
        isStarted = clothing.isNotEmpty() || shoes.isNotEmpty() || essentials.isNotEmpty(),
        // Complete lines are in there too, and add nothing.
        neededCount = stillNeededCount(slots.await(), clothing, essentials, shoeSizes.await(), shoes),
    )
}

internal class WardrobeCardViewModel(
    pregnancyId: String,
    pregnancies: PregnancyRepository,
    children: ChildRepository,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
) : ViewModel() {
    /** Also empty until everything has been read. */
    val wardrobes: StateFlow<List<BabyWardrobe>> =
        babyWardrobes(pregnancyId, pregnancies, children, inventory, slots, shoeSizes)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    companion object {
        fun factory(pregnancyId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                WardrobeCardViewModel(
                    pregnancyId = pregnancyId,
                    pregnancies = container.pregnancies,
                    children = container.children,
                    inventory = container.inventory,
                    slots = container.sizeSlots,
                    shoeSizes = container.shoeSizes,
                )
            }
        }
    }
}
