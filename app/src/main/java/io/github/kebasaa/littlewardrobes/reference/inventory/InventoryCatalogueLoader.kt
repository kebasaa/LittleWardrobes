package io.github.kebasaa.littlewardrobes.reference.inventory

import android.content.res.AssetManager
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvRow
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvTable
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeScale
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots

/**
 * Reads and checks the catalogue files (work_plan.md B10). Wrong data throws
 * [IllegalArgumentException] with the file and line.
 */
object InventoryCatalogueLoader {
    private const val CATEGORIES = "inventory/categories.csv"
    private const val CATALOGUE = "inventory/catalogue.csv"
    private const val SUGGESTED = "inventory/suggested.csv"

    private val CATEGORY_COLUMNS = listOf("key", "kind", "illustration", "sort_order")
    private val CATALOGUE_COLUMNS = listOf(
        "key", "category_key", "illustration", "features",
        "size_from", "size_to", "age_from_months", "age_to_months", "seasons", "sort_order",
    )
    private val SUGGESTED_COLUMNS = listOf("key", "size_from", "size_to", "season", "count")

    private val KEY = Regex("(clothing|essential|shoes)\\.[a-z0-9_]+")
    private val ILLUSTRATION = Regex("ill_[a-z0-9_]+")
    private val FEATURE = Regex("[a-z0-9_]+")

    /** Of each group a garment can have at most one, or its drawing could not be right. */
    private val EXCLUSIVE_FEATURES = listOf(
        setOf("one_piece", "two_piece"),
        setOf("long_sleeves", "short_sleeves", "sleeveless"),
        setOf("long_legs", "calf_legs", "short_legs", "no_legs"),
        setOf("closed_feet", "open_feet"),
        setOf("thin_straps", "wide_straps"),
    )

    /** SPRING and AUTUMN are hidden unless the four-season view is on (SEA-02). */
    private val ALWAYS_VISIBLE_SEASONS = setOf(Season.YEAR_ROUND, Season.SUMMER, Season.WINTER)

    /** Reads files, so call it off the main thread. */
    fun load(assets: AssetManager, slots: SizeSlots, shoes: ShoeSizes = ShoeSizes.load(assets)): InventoryCatalogue {
        fun read(file: String): String =
            assets.open("reference/$file").bufferedReader().use { it.readText() }
        return parse(read(CATEGORIES), read(CATALOGUE), read(SUGGESTED), slots, shoes)
    }

    /** @param shoes the shoe sizes; without them, a catalogue with shoes is refused. */
    fun parse(
        categoriesCsv: String,
        catalogueCsv: String,
        suggestedCsv: String,
        slots: SizeSlots,
        shoes: ShoeSizes = ShoeSizes.NONE,
    ): InventoryCatalogue {
        val categories = parseCategories(categoriesCsv)
        val items = parseItems(catalogueCsv, categories, slots, shoes)
        val suggested = parseSuggested(suggestedCsv, items, slots, shoes)
        return InventoryCatalogue(categories, items, suggested, slots, shoes)
    }

    private fun parseCategories(csv: String): List<CatalogueCategory> {
        val keys = mutableSetOf<String>()
        val illustrations = mutableSetOf<String>()
        val sortOrders = mutableSetOf<Int>()
        return CsvTable.parse(CATEGORIES, csv, CATEGORY_COLUMNS).rows.map { row ->
            val category = CatalogueCategory(
                key = row.text("key"),
                kind = row.enumOf<InventoryKind>("kind", row.text("kind")),
                illustration = row.text("illustration"),
                sortOrder = row.int("sort_order"),
            )
            checkKey(row, category.key, category.kind)
            if (!keys.add(category.key)) row.fail("the key ${category.key} is used twice")
            checkIllustration(row, category.illustration)
            if (!illustrations.add(category.illustration)) {
                row.fail("the illustration ${category.illustration} is used twice")
            }
            if (!sortOrders.add(category.sortOrder)) row.fail("sort_order ${category.sortOrder} is used twice")
            category
        }.sortedBy { it.sortOrder }
    }

    private fun parseItems(
        csv: String,
        categories: List<CatalogueCategory>,
        slots: SizeSlots,
        shoes: ShoeSizes,
    ): List<CatalogueItem> {
        val categoriesByKey = categories.associateBy { it.key }
        val keys = mutableSetOf<String>()
        val illustrations = categories.mapTo(mutableSetOf()) { it.illustration }
        val sortOrders = mutableSetOf<Pair<String, Int>>()
        return CsvTable.parse(CATALOGUE, csv, CATALOGUE_COLUMNS).rows.map { row ->
            val categoryKey = row.text("category_key")
            val category = categoriesByKey[categoryKey] ?: row.fail("unknown category $categoryKey")
            val ownIllustration = row.textOrNull("illustration")
            val item = CatalogueItem(
                key = row.text("key"),
                category = category,
                illustration = ownIllustration ?: category.illustration,
                features = row.list("features").toSet(),
                sizeFrom = row.textOrNull("size_from"),
                sizeTo = row.textOrNull("size_to"),
                ageFromMonths = row.intOrNull("age_from_months"),
                ageToMonths = row.intOrNull("age_to_months"),
                seasons = row.list("seasons").map { row.enumOf<Season>("seasons", it) }.toSet(),
                sortOrder = row.int("sort_order"),
            )
            checkKey(row, item.key, item.kind)
            if (!keys.add(item.key)) row.fail("the key ${item.key} is used twice")
            if (ownIllustration != null) {
                checkIllustration(row, ownIllustration)
                if (!illustrations.add(ownIllustration)) row.fail("the illustration $ownIllustration is used twice")
            }
            if (!sortOrders.add(categoryKey to item.sortOrder)) {
                row.fail("sort_order ${item.sortOrder} is used twice in $categoryKey")
            }
            when (item.kind) {
                InventoryKind.CLOTHING -> checkClothing(row, item, ownIllustration, slots)
                InventoryKind.ESSENTIAL -> checkEssential(row, item)
                InventoryKind.SHOES -> checkShoes(row, item, ownIllustration, shoes)
            }
            item
        }.sortedWith(compareBy({ it.category.sortOrder }, { it.sortOrder }))
    }

    private fun checkClothing(row: CsvRow, item: CatalogueItem, ownIllustration: String?, slots: SizeSlots) {
        checkSized(row, item, ownIllustration, slots, "a clothing item")
        EXCLUSIVE_FEATURES.forEach { group ->
            val both = item.features.intersect(group)
            if (both.size > 1) row.fail("these features exclude each other: $both")
        }
    }

    /** Like clothing, with shoe sizes and without the groups of features that only garments have (INV-12). */
    private fun checkShoes(row: CsvRow, item: CatalogueItem, ownIllustration: String?, shoes: ShoeSizes) {
        checkSized(row, item, ownIllustration, shoes, "a pair of shoes")
    }

    /** What clothing and shoes have in common: a drawing, sizes of their [scale], seasons and features. */
    private fun checkSized(
        row: CsvRow,
        item: CatalogueItem,
        ownIllustration: String?,
        scale: SizeScale,
        what: String,
    ) {
        if (ownIllustration == null) row.fail("$what needs an illustration")
        if (item.sizeFrom == null || item.sizeTo == null) row.fail("$what needs size_from and size_to")
        checkSizes(row, item.sizeFrom, item.sizeTo, scale)
        if (item.ageFromMonths != null || item.ageToMonths != null) {
            row.fail("$what has sizes, not ages")
        }
        if (item.seasons.none { it in ALWAYS_VISIBLE_SEASONS }) {
            row.fail("seasons needs YEAR_ROUND, SUMMER or WINTER")
        }
        if (item.features.isEmpty()) row.fail("$what needs features")
        item.features.firstOrNull { !FEATURE.matches(it) }?.let { row.fail("not a feature name: $it") }
    }

    private fun checkEssential(row: CsvRow, item: CatalogueItem) {
        if (item.sizeFrom != null || item.sizeTo != null) row.fail("an essential has no sizes")
        if (item.seasons.isNotEmpty()) row.fail("an essential has no seasons")
        if (item.features.isNotEmpty()) row.fail("an essential has no features")
        if (item.ageToMonths != null && item.ageToMonths <= (item.ageFromMonths ?: 0)) {
            row.fail("the ages are not increasing")
        }
    }

    private fun parseSuggested(
        csv: String,
        items: List<CatalogueItem>,
        slots: SizeSlots,
        shoes: ShoeSizes,
    ): List<SuggestedCount> {
        val itemsByKey = items.associateBy { it.key }
        val covered = mutableSetOf<Triple<String, String?, Season?>>()
        return CsvTable.parse(SUGGESTED, csv, SUGGESTED_COLUMNS).rows.map { row ->
            val itemKey = row.text("key")
            val item = itemsByKey[itemKey] ?: row.fail("unknown item $itemKey")
            val suggestion = SuggestedCount(
                itemKey = itemKey,
                sizeFrom = row.textOrNull("size_from"),
                sizeTo = row.textOrNull("size_to"),
                season = row.textOrNull("season")?.let { row.enumOf<Season>("season", it) },
                count = row.int("count"),
            )
            if (suggestion.count == 0) row.fail("a suggested count must be at least 1")
            val scale: SizeScale = if (item.kind == InventoryKind.SHOES) shoes else slots
            sizesCovered(row, item, suggestion, scale).forEach { sizeKey ->
                if (!covered.add(Triple(itemKey, sizeKey, suggestion.season))) {
                    row.fail("$itemKey already has a count for size $sizeKey and season ${suggestion.season}")
                }
            }
            suggestion
        }
    }

    /** The sizes a suggestion is for; only null for essentials. */
    private fun sizesCovered(
        row: CsvRow,
        item: CatalogueItem,
        suggestion: SuggestedCount,
        scale: SizeScale,
    ): List<String?> {
        val from = suggestion.sizeFrom
        val to = suggestion.sizeTo
        if (item.kind == InventoryKind.ESSENTIAL) {
            if (from != null || to != null || suggestion.season != null) {
                row.fail("an essential has no sizes and no season")
            }
            return listOf(null)
        }
        if (from == null || to == null || suggestion.season == null) {
            val what = if (item.kind == InventoryKind.SHOES) "shoes need" else "clothing needs"
            row.fail("$what size_from, size_to and season")
        }
        checkSizes(row, from, to, scale)
        val sizes = scale.indexOf(from)..scale.indexOf(to)
        // checkSized made sure that clothing and shoes have both.
        val itemFrom = scale.indexOf(requireNotNull(item.sizeFrom))
        val itemTo = scale.indexOf(requireNotNull(item.sizeTo))
        if (sizes.first < itemFrom || sizes.last > itemTo) {
            row.fail("the sizes $from to $to go beyond those of ${item.key}")
        }
        return sizes.map { scale.all[it].key }
    }

    private fun checkSizes(row: CsvRow, from: String, to: String, scale: SizeScale) {
        if (from !in scale) row.fail("unknown size $from")
        if (to !in scale) row.fail("unknown size $to")
        if (scale.indexOf(from) > scale.indexOf(to)) row.fail("the sizes are not in order: $from to $to")
    }

    private fun checkKey(row: CsvRow, key: String, kind: InventoryKind) {
        if (!KEY.matches(key) || !key.startsWith("${kind.name.lowercase()}.")) {
            row.fail("$key is not a valid key for $kind")
        }
    }

    private fun checkIllustration(row: CsvRow, illustration: String) {
        if (!ILLUSTRATION.matches(illustration)) row.fail("not an illustration name: $illustration")
        if (illustration == NEUTRAL_ILLUSTRATION) row.fail("$illustration is for custom items")
    }

    private inline fun <reified T : Enum<T>> CsvRow.enumOf(column: String, value: String): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fail("unknown $column: $value")
}
