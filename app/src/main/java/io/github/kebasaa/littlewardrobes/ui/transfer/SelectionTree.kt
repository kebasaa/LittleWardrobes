package io.github.kebasaa.littlewardrobes.ui.transfer

import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.domain.transfer.LineFilter
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeScale
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots

/** Something that one tap selects or clears: the lines with these IDs. */
internal interface Selectable {
    val lineIds: List<String>
}

/** The lines of one category, in one size and season or, for essentials, all of them. Never empty. */
internal data class CategoryNode(val lines: List<InventoryLineDetails>) : Selectable {
    val categoryId: String get() = lines.first().categoryId
    override val lineIds: List<String> get() = lines.map { it.line.id }
}

internal data class SeasonNode(val season: Season, val categories: List<CategoryNode>) : Selectable {
    override val lineIds: List<String> get() = categories.flatMap { it.lineIds }
}

/** A clothing size, or a shoe size. */
internal data class SizeNode(val size: InventorySize, val seasons: List<SeasonNode>) : Selectable {
    override val lineIds: List<String> get() = seasons.flatMap { it.lineIds }
}

/**
 * A child's whole inventory, as it can be selected (XFER-01): clothing by size, season and category, shoes by
 * shoe size, season and category (INV-12), essentials by category. Sizes and seasons are there only if they hold
 * something, so also a spring or autumn that the child's wardrobe would not offer otherwise (SEA-02).
 */
internal data class SelectionTree(
    val sizes: List<SizeNode>,
    val essentials: List<CategoryNode>,
    val shoes: List<SizeNode> = emptyList(),
) : Selectable {
    val lines: List<InventoryLineDetails>
        get() = ((sizes + shoes).flatMap { it.seasons }.flatMap { it.categories } + essentials).flatMap { it.lines }

    override val lineIds: List<String> get() = lines.map { it.line.id }

    val clothingIds: List<String> get() = sizes.flatMap { it.lineIds }
    val shoeIds: List<String> get() = shoes.flatMap { it.lineIds }
    val essentialIds: List<String> get() = essentials.flatMap { it.lineIds }

    /** The lines of each season in all clothing sizes together. */
    val seasonIds: Map<Season, List<String>> get() = seasonsOf(sizes)

    /** The lines of each season in all shoe sizes together. */
    val shoeSeasonIds: Map<Season, List<String>> get() = seasonsOf(shoes)

    private fun seasonsOf(sizes: List<SizeNode>): Map<Season, List<String>> =
        sizes.flatMap { it.seasons }.groupBy { it.season }.toSortedMap()
            .mapValues { (_, nodes) -> nodes.flatMap { it.lineIds } }
}

/**
 * [clothing], [essentials] and [shoes] are in display order. Sizes that only a newer app version knows are left
 * out.
 */
internal fun selectionTree(
    slots: SizeSlots,
    clothing: List<InventoryLineDetails>,
    essentials: List<InventoryLineDetails>,
    shoeSizes: ShoeSizes = ShoeSizes.NONE,
    shoes: List<InventoryLineDetails> = emptyList(),
): SelectionTree = SelectionTree(
    sizes = sizeNodes(slots, clothing),
    essentials = categoryNodes(essentials),
    shoes = sizeNodes(shoeSizes, shoes),
)

private fun sizeNodes(scale: SizeScale, lines: List<InventoryLineDetails>): List<SizeNode> =
    lines.groupBy { it.line.sizeKey }
        .mapNotNull { (sizeKey, inSize) -> sizeKey?.let { scale[it] }?.let { SizeNode(it, seasonNodes(inSize)) } }
        .filter { it.seasons.isNotEmpty() }
        .sortedBy { scale.indexOf(it.size.key) }

private fun seasonNodes(lines: List<InventoryLineDetails>): List<SeasonNode> = lines.groupBy { it.line.season }
    .mapNotNull { (season, inSeason) -> season?.let { SeasonNode(it, categoryNodes(inSeason)) } }
    .sortedBy { it.season }

private fun categoryNodes(lines: List<InventoryLineDetails>): List<CategoryNode> =
    lines.groupBy { it.categoryId }.values.map { CategoryNode(it) }

/** One row of the list. [key] is also what is remembered about an open size or category. */
internal sealed interface SelectionRow {
    val key: String

    data class Kind(val kind: InventoryKind, override val lineIds: List<String>) : SelectionRow, Selectable {
        override val key: String get() = "kind-$kind"
    }

    /** The chips that select a season in all sizes of clothing or of shoes. */
    data class AllSizes(val kind: InventoryKind, val seasons: Map<Season, List<String>>) : SelectionRow {
        override val key: String get() = "all-sizes-$kind"
    }

    data class Size(val node: SizeNode, val isOpen: Boolean) : SelectionRow {
        override val key: String get() = sizeRowKey(node.size.key)
    }

    data class InSeason(val sizeKey: String, val node: SeasonNode) : SelectionRow {
        override val key: String get() = "season-$sizeKey-${node.season}"
    }

    /** @param isOpen only an essentials category can be opened and closed; null for one of clothing. */
    data class Category(override val key: String, val node: CategoryNode, val isOpen: Boolean?) : SelectionRow

    data class Line(val line: InventoryLineDetails) : SelectionRow {
        override val key: String get() = "line-${line.line.id}"
    }
}

internal fun sizeRowKey(sizeKey: String): String = "size-$sizeKey"

internal fun essentialsRowKey(categoryId: String): String = "essentials-$categoryId"

/** The rows to show while the sizes and essentials categories with these keys are [open]. */
internal fun SelectionTree.rows(open: Set<String>): List<SelectionRow> = buildList {
    if (sizes.isNotEmpty()) {
        add(SelectionRow.Kind(InventoryKind.CLOTHING, clothingIds))
        if (sizes.size > 1) add(SelectionRow.AllSizes(InventoryKind.CLOTHING, seasonIds))
    }
    addSizes(sizes, open)
    if (shoes.isNotEmpty()) {
        add(SelectionRow.Kind(InventoryKind.SHOES, shoeIds))
        if (shoes.size > 1) add(SelectionRow.AllSizes(InventoryKind.SHOES, shoeSeasonIds))
    }
    addSizes(shoes, open)
    if (essentials.isNotEmpty()) add(SelectionRow.Kind(InventoryKind.ESSENTIAL, essentialIds))
    for (category in essentials) {
        val key = essentialsRowKey(category.categoryId)
        add(SelectionRow.Category(key, category, isOpen = key in open))
        if (key in open) category.lines.forEach { add(SelectionRow.Line(it)) }
    }
}

/** The rows of [sizes], of clothing or of shoes, while those with these keys are [open]. */
private fun MutableList<SelectionRow>.addSizes(sizes: List<SizeNode>, open: Set<String>) {
    for (size in sizes) {
        val isOpen = sizeRowKey(size.size.key) in open
        add(SelectionRow.Size(size, isOpen))
        if (!isOpen) continue
        for (season in size.seasons) {
            add(SelectionRow.InSeason(size.size.key, season))
            for (category in season.categories) {
                val key = "category-${size.size.key}-${season.season}-${category.categoryId}"
                add(SelectionRow.Category(key, category, isOpen = null))
                category.lines.forEach { add(SelectionRow.Line(it)) }
            }
        }
    }
}

/**
 * The sizes and essentials categories that are open at the start, so that the parents see what they
 * came with. One that [filter] selects as a whole stays closed: its tick says it all. Not with [neutralOnly],
 * where only the lines say how many of their pieces are meant (XFER-08).
 */
internal fun SelectionTree.openAtStart(
    filter: LineFilter,
    selected: Set<String>,
    neutralOnly: Boolean = false,
): Set<String> {
    fun hasSelected(node: Selectable) = node.lineIds.any { it in selected }
    val isPartOfSize = filter.season != null || filter.categoryId != null || filter.lineId != null
    return (sizes + shoes).filter { (isPartOfSize || neutralOnly) && hasSelected(it) }
        .map { sizeRowKey(it.size.key) }.toSet() +
        essentials.filter { filter.lineId != null && hasSelected(it) }.map { essentialsRowKey(it.categoryId) }
}
