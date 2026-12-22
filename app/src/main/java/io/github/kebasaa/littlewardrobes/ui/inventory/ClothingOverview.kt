package io.github.kebasaa.littlewardrobes.ui.inventory

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeOption

/** What there is to choose from in the clothing view, and what is chosen. */
data class ClothingOverview(
    val sizeSystem: SizeSystem,
    val sizes: List<SizeOption>,
    val size: SizeSlot,
    /** SEA-02: spring and autumn are seasons of their own. */
    val fourSeasons: Boolean,
    /** Of the child: whose clothes these are without the neutral mark (XFER-08). */
    val gender: Gender,
)

/** @param sizeKey the size to show. */
internal fun clothingOverview(
    slots: SizeSlots,
    child: ChildEntity,
    sections: List<InventorySection>,
    sizeKey: String,
): ClothingOverview {
    // Another phone with a newer version of the app may have sizes that this one does not know.
    val known = sections.filter { it.sizeKey in slots }
    val missingBySize = known.groupBy { it.sizeKey }
        .mapValues { (_, inSize) -> inSize.sumOf { it.missingCount } }
    return ClothingOverview(
        sizeSystem = child.sizeSystem,
        sizes = slots.all.map { SizeOption(it, missingBySize[it.key] ?: 0) },
        size = slots.all[slots.indexOf(sizeKey)],
        fourSeasons = child.fourSeasons,
        gender = child.gender,
    )
}
