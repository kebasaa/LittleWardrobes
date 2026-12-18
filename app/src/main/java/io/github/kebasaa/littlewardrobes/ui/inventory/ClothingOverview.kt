package io.github.kebasaa.littlewardrobes.ui.inventory

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonOption
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeOption

/** What there is to choose from in the clothing view, and what is chosen. */
data class ClothingOverview(
    val sizeSystem: SizeSystem,
    val sizes: List<SizeOption>,
    val size: SizeSlot,
    /** The seasons shown for [size]. */
    val seasons: List<SeasonOption>,
    val season: Season,
    /** Whether the neutral mark is offered (XFER-08). The clothes of a neutral child count as neutral anyway. */
    val canBeNeutral: Boolean,
)

/** Shown only with the four-season view or if they hold lines (SEA-02). */
private val FOUR_SEASONS_ONLY = setOf(Season.SPRING, Season.AUTUMN)

/**
 * @param sizeKey the size to show.
 * @param chosenSeason stays chosen while they look at sizes that do not have this season.
 */
internal fun clothingOverview(
    slots: SizeSlots,
    child: ChildEntity,
    sections: List<InventorySection>,
    sizeKey: String,
    chosenSeason: Season,
): ClothingOverview {
    // Another phone with a newer version of the app may have sizes that this one does not know.
    val known = sections.filter { it.sizeKey in slots }
    val missingBySize = known.groupBy { it.sizeKey }
        .mapValues { (_, inSize) -> inSize.sumOf { it.missingCount } }
    val size = slots.all[slots.indexOf(sizeKey)]
    val missingBySeason = known.filter { it.sizeKey == size.key }.associate { it.season to it.missingCount }
    val seasons = Season.entries
        .filter { child.fourSeasons || it !in FOUR_SEASONS_ONLY || it in missingBySeason }
        .map { SeasonOption(it, missingBySeason[it] ?: 0) }
    return ClothingOverview(
        sizeSystem = child.sizeSystem,
        sizes = slots.all.map { SizeOption(it, missingBySize[it.key] ?: 0) },
        size = size,
        seasons = seasons,
        season = if (seasons.any { it.season == chosenSeason }) chosenSeason else Season.YEAR_ROUND,
        canBeNeutral = child.gender != Gender.NEUTRAL,
    )
}
