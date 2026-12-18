package io.github.kebasaa.littlewardrobes.domain.transfer

import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What was copied or moved, for the history (XFER-07, `InventoryTransfer.scope`), stored as JSON. It is
 * a summary of the selected lines: which sizes, seasons, categories and items there were among them.
 *
 * The names of the properties are stored, and sent to other phones: never rename one.
 */
@Serializable
data class TransferScope(
    /** Empty if only essentials were selected. */
    val sizes: List<String> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val categories: List<Entry> = emptyList(),
    val items: List<Entry> = emptyList(),
) {
    /**
     * @param key in the catalogue, null for one of the parents' own.
     * @param name the parents gave it then, null for the one in the catalogue.
     */
    @Serializable
    data class Entry(val key: String? = null, val name: String? = null)

    fun toJson(): String = Json.encodeToString(this)
}

/** The summary of the lines with these [lineIds]. */
fun Wardrobe.scopeOf(lineIds: Set<String>): TransferScope {
    val chosen = lines.filter { it.id in lineIds }
    val itemIds = chosen.map { it.itemId }.toSet()
    val chosenItems = items.filter { it.id in itemIds }
    val categoryIds = chosenItems.map { it.categoryId }.toSet()
    return TransferScope(
        sizes = chosen.mapNotNull { it.sizeKey }.distinct(),
        seasons = chosen.mapNotNull { it.season }.distinct().sorted(),
        categories = categories.filter { it.id in categoryIds }.map { TransferScope.Entry(it.builtInKey, it.name) },
        items = chosenItems.map { TransferScope.Entry(it.builtInKey, it.name) },
    )
}
