package io.github.kebasaa.littlewardrobes.domain.transfer

import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season

/**
 * What one child has, clothing and essentials (work_plan.md B3), as the transfer engine sees it. Only
 * what is there now: nothing that was removed. Each list is in display order.
 */
data class Wardrobe(
    val childId: String,
    val categories: List<WardrobeCategory> = emptyList(),
    /** Also those without a line, which the parents do not see. */
    val items: List<WardrobeItem> = emptyList(),
    val lines: List<WardrobeLine> = emptyList(),
)

data class WardrobeCategory(
    val id: String,
    val kind: InventoryKind,
    /** The key in the catalogue, null for one of the parents' own. */
    val builtInKey: String?,
    /** Null: the name from the catalogue. */
    val name: String?,
    val note: String?,
    val sortOrder: Int,
)

data class WardrobeItem(
    val id: String,
    val categoryId: String,
    val builtInKey: String?,
    val name: String?,
    val illustration: String,
    val sortOrder: Int,
)

/** Essentials have neither a size nor a season. */
data class WardrobeLine(
    val id: String,
    val itemId: String,
    val sizeKey: String?,
    val season: Season?,
    val have: Int,
    val want: Int,
    val note: String?,
    /** Set by the parents (XFER-08). */
    val neutral: NeutralMark = NeutralMark.None,
)

/**
 * A selection at one of the levels of XFER-01: every line that matches all the values given. Only
 * [sizeKey] is a whole size, only [season] a season in all sizes, [sizeKey] with [categoryId] a
 * category within a size. Without any value it selects nothing.
 */
data class LineFilter(
    val sizeKey: String? = null,
    val season: Season? = null,
    val categoryId: String? = null,
    val lineId: String? = null,
) {
    private val isEmpty: Boolean
        get() = sizeKey == null && season == null && categoryId == null && lineId == null

    fun matches(lineId: String, sizeKey: String?, season: Season?, categoryId: String): Boolean = !isEmpty &&
        (this.sizeKey == null || this.sizeKey == sizeKey) &&
        (this.season == null || this.season == season) &&
        (this.categoryId == null || this.categoryId == categoryId) &&
        (this.lineId == null || this.lineId == lineId)
}
