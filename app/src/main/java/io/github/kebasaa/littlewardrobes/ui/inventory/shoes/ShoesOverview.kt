package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes

/** What there is to choose from in the shoes view, and what is chosen. */
data class ShoesOverview(
    val sizes: List<ShoeSizeOption>,
    val size: ShoeSize,
    /** SEA-02, as for clothing: spring and autumn are seasons of their own. */
    val fourSeasons: Boolean,
)

/**
 * As `clothingOverview`, for shoes: all shoe sizes, and the one shown.
 *
 * @param sections of all sizes: those of clothing are left out here.
 * @param sizeKey the shoe size to show; a key this version does not know shows the smallest size.
 */
internal fun shoesOverview(
    sizes: ShoeSizes,
    child: ChildEntity,
    sections: List<InventorySection>,
    sizeKey: String,
): ShoesOverview {
    val known = sections.filter { it.sizeKey in sizes }
    val missingBySize = known.groupBy { it.sizeKey }
        .mapValues { (_, inSize) -> inSize.sumOf { it.missingCount } }
    return ShoesOverview(
        sizes = sizes.all.map { ShoeSizeOption(it, missingBySize[it.key] ?: 0) },
        size = sizes[sizeKey] ?: sizes.all.first(),
        fourSeasons = child.fourSeasons,
    )
}
