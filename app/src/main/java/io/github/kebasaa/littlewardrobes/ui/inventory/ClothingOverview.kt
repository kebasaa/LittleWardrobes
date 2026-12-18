package io.github.kebasaa.littlewardrobes.ui.inventory

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonOption
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeOption
import java.time.LocalDate

/** What there is to choose from in the clothing view, and what is chosen. */
data class ClothingOverview(
    val sizeSystem: SizeSystem,
    val sizes: List<SizeOption>,
    val size: SizeSlot,
    /** The seasons shown for [size]. */
    val seasons: List<SeasonOption>,
    val season: Season,
    /** How many pieces are still needed in all sizes together. */
    val missingCount: Int,
)

/** Shown only with the four-season view or if they hold lines (SEA-02). */
private val FOUR_SEASONS_ONLY = setOf(Season.SPRING, Season.AUTUMN)

/**
 * The size the wardrobe opens on: the latest recorded one, else the one for the child's age. An
 * expected baby counts as a newborn (work_plan.md B11), and a child older than the last size gets
 * the last one.
 */
internal fun startingSize(
    slots: SizeSlots,
    recordedSize: String?,
    birthDate: LocalDate?,
    today: LocalDate,
): SizeSlot {
    val recorded = recordedSize?.let { slots[it] }
    if (recorded != null) return recorded
    val months = if (birthDate == null || birthDate.isAfter(today)) 0 else completedMonths(birthDate, today)
    return slots.forAge(months) ?: slots.all.last()
}

/**
 * @param chosenSize what the parents tapped, null until they do.
 * @param chosenSeason stays chosen while they look at sizes that do not have this season.
 */
internal fun clothingOverview(
    slots: SizeSlots,
    child: ChildEntity,
    recordedSize: String?,
    sections: List<InventorySection>,
    chosenSize: String?,
    chosenSeason: Season,
    today: LocalDate,
): ClothingOverview {
    // Another phone with a newer version of the app may have sizes that this one does not know.
    val known = sections.filter { it.sizeKey in slots }
    val missingBySize = known.groupBy { it.sizeKey }
        .mapValues { (_, inSize) -> inSize.sumOf { it.missingCount } }
    val size = chosenSize?.let { slots[it] } ?: startingSize(slots, recordedSize, child.birthDate, today)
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
        missingCount = missingBySize.values.sum(),
    )
}
