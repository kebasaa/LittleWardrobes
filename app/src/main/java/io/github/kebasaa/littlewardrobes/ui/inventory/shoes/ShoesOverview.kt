package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonOption

/** What there is to choose from in the shoes view, and what is chosen. */
data class ShoesOverview(
    val sizes: List<ShoeSizeOption>,
    val size: ShoeSize,
    /** The seasons shown for [size]. */
    val seasons: List<SeasonOption>,
    val season: Season,
)

/** Shown only with the four-season view or if they hold lines (SEA-02), as for clothing. */
private val FOUR_SEASONS_ONLY = setOf(Season.SPRING, Season.AUTUMN)

/**
 * As `clothingOverview`, for shoes: all shoe sizes, and the seasons of the one shown.
 *
 * @param sections of all sizes: those of clothing are left out here.
 * @param sizeKey the shoe size to show; a key this version does not know shows the smallest size.
 * @param chosenSeason stays chosen while they look at sizes that do not have this season.
 */
internal fun shoesOverview(
    sizes: ShoeSizes,
    child: ChildEntity,
    sections: List<InventorySection>,
    sizeKey: String,
    chosenSeason: Season,
): ShoesOverview {
    val known = sections.filter { it.sizeKey in sizes }
    val missingBySize = known.groupBy { it.sizeKey }
        .mapValues { (_, inSize) -> inSize.sumOf { it.missingCount } }
    val size = sizes[sizeKey] ?: sizes.all.first()
    val missingBySeason = known.filter { it.sizeKey == size.key }.associate { it.season to it.missingCount }
    val seasons = Season.entries
        .filter { child.fourSeasons || it !in FOUR_SEASONS_ONLY || it in missingBySeason }
        .map { SeasonOption(it, missingBySeason[it] ?: 0) }
    return ShoesOverview(
        sizes = sizes.all.map { ShoeSizeOption(it, missingBySize[it.key] ?: 0) },
        size = size,
        seasons = seasons,
        season = if (seasons.any { it.season == chosenSeason }) chosenSeason else Season.YEAR_ROUND,
    )
}
