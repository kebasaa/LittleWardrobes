package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueCategory
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueItem
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogue
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.text.Normalizer
import java.util.Locale

/** An item to choose, from the catalogue or the parents' own. */
data class ItemChoice(
    /** The ID of the child's row, which a built-in item has only once it has been chosen. */
    val id: String,
    /** Null for an own item. */
    val builtIn: CatalogueItem?,
    /** The name the parents gave it. */
    val customName: String?,
    /** Drawable name. */
    val illustration: String,
    /** Whether it suits the size or the age (INV-03). Own items always do. */
    val isTypical: Boolean,
    /** Whether the size and season, or the essentials, have it already. */
    val isSelected: Boolean,
)

/** A category with everything that can be chosen in it. */
data class CategoryChoices(
    /** The ID of the child's row, as in [ItemChoice]. */
    val id: String,
    /** Null for an own category. */
    val builtIn: CatalogueCategory?,
    val customName: String?,
    val items: List<ItemChoice>,
)

/**
 * Everything that can be added to [place]: the catalogue, then what the parents added themselves.
 * In each category comes first what is typical for the size or age, and of that what is for the
 * season (INV-03, B10). What is selected does not change the order, so nothing moves with a tap.
 *
 * @param ageMonths decides for essentials; an expected baby counts as a newborn (B11).
 * @param categories the child's rows, and [items] too: they have the names the parents gave.
 */
internal fun catalogueChoices(
    childId: String,
    catalogue: InventoryCatalogue,
    place: InventoryPlace,
    ageMonths: Int,
    categories: List<InventoryCategoryEntity>,
    items: List<InventoryItemEntity>,
    selectedIds: Set<String>,
): List<CategoryChoices> {
    val categoryNames = categories.associate { it.id to it.customName }
    val itemNames = items.associate { it.id to it.customName }
    val ownItems = items.filter { it.builtInKey == null }.groupBy { it.categoryId }

    fun isTypical(item: CatalogueItem): Boolean =
        if (place.sizeKey != null) {
            catalogue.isTypicalForSize(item, place.sizeKey)
        } else {
            catalogue.isTypicalForAge(item, ageMonths)
        }

    fun isForSeason(item: CatalogueItem): Boolean =
        place.season == null || place.season in item.seasons || Season.YEAR_ROUND in item.seasons

    fun ownItemsIn(categoryId: String): List<ItemChoice> = ownItems[categoryId].orEmpty().map {
        ItemChoice(
            id = it.id,
            builtIn = null,
            customName = it.customName,
            illustration = it.illustrationKey,
            isTypical = true,
            isSelected = it.id in selectedIds,
        )
    }

    val builtIn = catalogue.categories.filter { it.kind == place.kind }.map { category ->
        val categoryId = FixedIds.inventoryCategory(childId, category.key)
        val fromCatalogue = catalogue.itemsIn(category.key)
            .sortedWith(
                compareByDescending<CatalogueItem> { isTypical(it) }.thenByDescending { isForSeason(it) },
            )
            .map { item ->
                val id = FixedIds.inventoryItem(childId, item.key)
                ItemChoice(
                    id = id,
                    builtIn = item,
                    customName = itemNames[id],
                    illustration = item.illustration,
                    isTypical = isTypical(item),
                    isSelected = id in selectedIds,
                )
            }
        CategoryChoices(
            id = categoryId,
            builtIn = category,
            customName = categoryNames[categoryId],
            items = fromCatalogue + ownItemsIn(categoryId),
        )
    }
    val own = categories.filter { it.builtInKey == null }.map {
        CategoryChoices(id = it.id, builtIn = null, customName = it.customName, items = ownItemsIn(it.id))
    }
    return builtIn + own
}

/**
 * The items to show without a search: the typical ones, or all of them with [showAll].
 *
 * @param always the items to show in any case, because they are or were selected.
 */
internal fun List<CategoryChoices>.suggested(showAll: Boolean, always: Set<String>): List<CategoryChoices> =
    map { category -> category.copy(items = category.items.filter { showAll || it.isTypical || it.id in always }) }
        // An own category stays even when it is empty, so that it can be renamed and removed.
        .filter { it.items.isNotEmpty() || it.builtIn == null }

/**
 * The names of the choices and the search in them. Looking a name up in the resources is slow for
 * every letter typed, so each is looked up once.
 */
internal class ChoiceNames(private val names: CatalogueNames) {
    private class CatalogueEntry(val name: String, val alsoKnownAs: List<String>)

    private val entries = HashMap<String, CatalogueEntry>()
    private val categories = HashMap<String, String>()

    private fun entry(item: CatalogueItem): CatalogueEntry =
        entries.getOrPut(item.key) { CatalogueEntry(names.item(item.key), names.alsoKnownAs(item.key)) }

    fun nameOf(item: ItemChoice): String =
        item.customName?.takeIf { it.isNotBlank() } ?: item.builtIn?.let { entry(it).name }.orEmpty()

    fun nameOf(category: CategoryChoices): String =
        category.customName?.takeIf { it.isNotBlank() }
            ?: category.builtIn?.let { categories.getOrPut(it.key) { names.category(it.key) } }.orEmpty()

    /** The name in the catalogue, if the parents gave the item another one (INV-08). */
    fun standardNameOf(item: ItemChoice): String? =
        item.builtIn?.let { entry(it).name }?.takeIf { it != nameOf(item) }

    /** The other name by which [query] found the item; null if its own name explains it. */
    fun matchedOtherName(item: ItemChoice, query: String): String? {
        val words = searchWords(query)
        if (words.isEmpty() || item.builtIn == null || words.all { it in nameOf(item).forSearch() }) return null
        return entry(item.builtIn).alsoKnownAs.firstOrNull { name -> words.all { it in name.forSearch() } }
    }

    /**
     * The items with all words of [query] in their names: the parents' own name, the one in the
     * catalogue and its other names. An own name of a category finds everything in it. Also finds
     * what is not typical for the size or age.
     */
    fun search(choices: List<CategoryChoices>, query: String): List<CategoryChoices> {
        val words = searchWords(query)
        return choices.map { category ->
            val ownCategoryName = category.customName.orEmpty()
            category.copy(
                items = category.items.filter { item ->
                    val builtIn = item.builtIn?.let { entry(it) }
                    val texts = listOfNotNull(item.customName, builtIn?.name, ownCategoryName) +
                        builtIn?.alsoKnownAs.orEmpty()
                    val searchable = texts.joinToString("\n") { it.forSearch() }
                    words.all { it in searchable }
                },
            )
        }.filter { it.items.isNotEmpty() }
    }
}

/** Accents, once they are separated from their letters, and what may be left out of a word. */
private val IGNORED = Regex("[\\p{Mn}'’\\-]")
private val SPACES = Regex("\\s+")

/** Without capitals, accents and hyphens, so that "tshirt" finds "T-shirt" and "pique" "piqué". */
internal fun String.forSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(IGNORED, "").lowercase(Locale.ROOT)

private fun searchWords(query: String): List<String> =
    query.forSearch().split(SPACES).filter { it.isNotEmpty() }
