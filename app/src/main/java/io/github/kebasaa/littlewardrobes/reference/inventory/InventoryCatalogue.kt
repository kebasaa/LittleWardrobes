package io.github.kebasaa.littlewardrobes.reference.inventory

import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeScale
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots

/**
 * What an inventory category holds (work_plan.md B3): clothing by clothing size and season, essentials without
 * either, shoes by shoe size and season (INV-12). The names are the stored values.
 */
enum class InventoryKind { CLOTHING, ESSENTIAL, SHOES }

/** When clothing is worn (work_plan.md SEA-01, SEA-02). The names are the stored values. */
enum class Season { YEAR_ROUND, SUMMER, WINTER, SPRING, AUTUMN }

/** The drawing for the parents' own items, a neutral tag. */
const val NEUTRAL_ILLUSTRATION = "ill_custom"

/** A built-in category, e.g. `clothing.one_pieces`. Its name is CatalogueNames.category. */
data class CatalogueCategory(
    val key: String,
    val kind: InventoryKind,
    /** Drawable name. */
    val illustration: String,
    val sortOrder: Int,
)

/**
 * A built-in item, e.g. `clothing.sleepsuit_footed` or `essential.bottle`. Its names are
 * CatalogueNames.item and CatalogueNames.alsoKnownAs.
 */
data class CatalogueItem(
    val key: String,
    val category: CatalogueCategory,
    /** Drawable name. An essential without a drawing of its own has its category's. */
    val illustration: String,
    /** What the drawing must show (ILLUSTRATIONS.md). Empty for essentials. */
    val features: Set<String>,
    /**
     * Keys of the smallest and largest size the item is typical for: clothing sizes, or shoe sizes for shoes.
     * Null for essentials.
     */
    val sizeFrom: String?,
    val sizeTo: String?,
    /** Ages the item is typical for, from (included) to (not included). Null means no limit. */
    val ageFromMonths: Int?,
    val ageToMonths: Int?,
    /** Where the item is suggested first. Empty for essentials. */
    val seasons: Set<Season>,
    val sortOrder: Int,
) {
    val kind: InventoryKind get() = category.kind
}

/** One row of `suggested.csv`. Essentials have no sizes and no season. */
data class SuggestedCount(
    val itemKey: String,
    val sizeFrom: String?,
    val sizeTo: String?,
    val season: Season?,
    val count: Int,
)

/**
 * The built-in categories and items with their suggestions (work_plan.md B10), from
 * `assets/reference/inventory/`. Nothing here is in the database: a child gets rows only for what
 * the parents select. See [InventoryCatalogueLoader].
 */
class InventoryCatalogue internal constructor(
    /** In display order, clothing first. */
    val categories: List<CatalogueCategory>,
    /** In display order within their category. */
    val items: List<CatalogueItem>,
    val suggestedCounts: List<SuggestedCount>,
    private val slots: SizeSlots,
    private val shoes: ShoeSizes,
) {
    private val categoriesByKey = categories.associateBy { it.key }
    private val itemsByKey = items.associateBy { it.key }
    private val itemsByCategory = items.groupBy { it.category.key }
    private val countsByItem = suggestedCounts.groupBy { it.itemKey }

    fun category(key: String): CatalogueCategory? = categoriesByKey[key]

    fun item(key: String): CatalogueItem? = itemsByKey[key]

    fun itemsIn(categoryKey: String): List<CatalogueItem> = itemsByCategory[categoryKey].orEmpty()

    /**
     * Whether clothing or shoes are typical for a size (INV-03): a clothing size for clothing, a shoe size for
     * shoes. Essentials fit every size.
     */
    fun isTypicalForSize(item: CatalogueItem, sizeKey: String): Boolean =
        covers(scaleOf(item.kind), item.sizeFrom, item.sizeTo, sizeKey)

    /** Whether an essential is typical for an age (ESS-02). Clothing goes by size instead. */
    fun isTypicalForAge(item: CatalogueItem, ageMonths: Int): Boolean =
        ageMonths >= (item.ageFromMonths ?: 0) &&
            (item.ageToMonths == null || ageMonths < item.ageToMonths)

    /**
     * The suggested "want" count for a new line (INV-05), null without a documented source. A
     * season without a number of its own takes the year-round one. Essentials have neither size
     * nor season.
     */
    fun suggestedCount(itemKey: String, sizeKey: String? = null, season: Season? = null): Int? {
        val scale = scaleOf(itemsByKey[itemKey]?.kind ?: InventoryKind.CLOTHING)
        val rows = countsByItem[itemKey].orEmpty().filter { covers(scale, it.sizeFrom, it.sizeTo, sizeKey) }
        val row = rows.firstOrNull { it.season == season }
            ?: rows.firstOrNull { it.season == Season.YEAR_ROUND }
        return row?.count
    }

    private fun scaleOf(kind: InventoryKind): SizeScale = if (kind == InventoryKind.SHOES) shoes else slots

    /** A size of the other kind, or one this version does not know, is not covered. */
    private fun covers(scale: SizeScale, from: String?, to: String?, sizeKey: String?): Boolean {
        if (from == null || to == null) return true
        if (sizeKey == null || sizeKey !in scale) return false
        return scale.indexOf(sizeKey) in scale.indexOf(from)..scale.indexOf(to)
    }
}
