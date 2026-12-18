package io.github.kebasaa.littlewardrobes.domain.prediction

import io.github.kebasaa.littlewardrobes.reference.inventory.Season

/** The counts of one inventory line. Essentials have neither a size nor a season and are left out. */
data class LineCount(
    val sizeKey: String?,
    val season: Season?,
    val categoryId: String,
    val have: Int,
    val want: Int,
)

/** How many pieces of a category are still needed for a season in one size (PRED-04); at least 1. */
data class Shortfall(val season: Season, val categoryId: String, val missing: Int)

/** The shortfalls in the current size and in the next one. [next] is empty if there is no next size. */
data class SizeShortfalls(val current: List<Shortfall>, val next: List<Shortfall>)

/** What is still needed in the current size and in the next one, however far away that is. */
fun SizePrediction.shortfalls(lines: List<LineCount>): SizeShortfalls = SizeShortfalls(
    current = shortfallsIn(currentSize, lines),
    next = next?.let { shortfallsIn(it.sizeKey, lines) }.orEmpty(),
)

/**
 * What is still needed in one size, by season and then in the order of [lines]. Too many of one item
 * do not make up for another one that is missing, as in the rest of the wardrobe (INV-06).
 */
fun shortfallsIn(sizeKey: String, lines: List<LineCount>): List<Shortfall> {
    val missing = LinkedHashMap<Pair<Season, String>, Int>()
    for (line in lines) {
        val season = line.season ?: continue
        val count = line.want - line.have
        if (line.sizeKey != sizeKey || count <= 0) continue
        val group = season to line.categoryId
        missing[group] = (missing[group] ?: 0) + count
    }
    return missing.map { (group, count) -> Shortfall(group.first, group.second, count) }
        .sortedBy { it.season }
}
