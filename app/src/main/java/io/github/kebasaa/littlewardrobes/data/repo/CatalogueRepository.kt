package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueCategory
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueItem
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Where a line is in the inventory: a size and a season for clothing and shoes, neither for essentials. A shoe size
 * (`shoe_eu24`) tells shoes from clothing (`eu68`).
 */
data class InventoryPlace(val sizeKey: String? = null, val season: Season? = null) {
    val kind: InventoryKind
        get() = when {
            sizeKey == null -> InventoryKind.ESSENTIAL
            ShoeSizes.isShoeSize(sizeKey) -> InventoryKind.SHOES
            else -> InventoryKind.CLOTHING
        }
}

val InventoryLineEntity.place: InventoryPlace get() = InventoryPlace(sizeKey, season)

/** The category for a new item of the parents' own. */
sealed interface ItemCategory {
    data class BuiltIn(val category: CatalogueCategory) : ItemCategory

    /** One the parents made earlier, by its ID. */
    data class Own(val id: String) : ItemCategory

    data class New(val name: String) : ItemCategory
}

/** The rows that one removal removed, for [CatalogueRepository.undo]. */
data class InventoryRemoval(
    val categoryIds: List<String> = emptyList(),
    val itemIds: List<String> = emptyList(),
    val lineIds: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = categoryIds.isEmpty() && itemIds.isEmpty() && lineIds.isEmpty()
}

/**
 * What the parents choose, name, note and remove in a child's inventory (INV-04, INV-08…INV-11),
 * for clothing and essentials. A child gets the row of a built-in category or item when the parents
 * first choose it (work_plan.md B3). Every function is one transaction.
 */
class CatalogueRepository(
    database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val inventory: InventoryRepository,
) {
    private val categoryDao = database.inventoryCategoryDao()
    private val itemDao = database.inventoryItemDao()
    private val lineDao = database.inventoryLineDao()

    /** The categories a child has rows for, built-in and own, also those without lines. */
    fun categories(childId: String, kind: InventoryKind): Flow<List<InventoryCategoryEntity>> =
        categoryDao.observeByChild(childId, kind)

    /** The items a child has rows for, of all kinds, also those without lines. */
    fun items(childId: String): Flow<List<InventoryItemEntity>> = itemDao.observeByChild(childId)

    /** The IDs of the items that have a line in [place]. */
    fun selectedItems(childId: String, place: InventoryPlace): Flow<Set<String>> {
        val lines: Flow<List<InventoryLineDetails>> = if (place.sizeKey != null && place.season != null) {
            inventory.clothing(childId, place.sizeKey, place.season)
        } else {
            inventory.lines(childId, InventoryKind.ESSENTIAL)
        }
        return lines.map { all -> all.map { it.line.itemId }.toSet() }.distinctUntilChanged()
    }

    /**
     * Adds [item] of the catalogue to [place], with the child's category and item if they do not
     * exist yet. If it is there already, nothing changes.
     */
    suspend fun addBuiltIn(
        childId: String,
        item: CatalogueItem,
        place: InventoryPlace,
        want: Int = 0,
    ): InventoryLineEntity {
        require(item.kind == place.kind) { "${item.key} does not belong to ${place.kind}" }
        return writer.transaction {
            val category = addBuiltInCategory(childId, item.category)
            val row = writer.add(
                tables.inventoryItems,
                InventoryItemEntity(
                    id = FixedIds.inventoryItem(childId, item.key),
                    childId = childId,
                    categoryId = category.id,
                    builtInKey = item.key,
                    illustrationKey = item.illustration,
                    sortOrder = item.sortOrder,
                ),
            )
            inventory.addLine(row, place.sizeKey, place.season, want = want)
        }
    }

    /**
     * Adds an item of the parents' own to [place]. Nothing changes if it is there already. Null if
     * there is no such item, or no longer.
     */
    suspend fun addOwn(itemId: String, place: InventoryPlace): InventoryLineEntity? = writer.transaction {
        val item = itemDao.findById(itemId)
        if (item == null || item.sync.deletedAt != null) {
            null
        } else {
            inventory.addLine(item, place.sizeKey, place.season)
        }
    }

    /** Creates an item of the parents' own, in a new [category] if need be, and adds it to [place]. */
    suspend fun createItem(
        childId: String,
        name: String,
        category: ItemCategory,
        illustration: String,
        place: InventoryPlace,
    ): InventoryLineEntity = writer.transaction {
        val item = writer.add(
            tables.inventoryItems,
            InventoryItemEntity(
                id = uuidV7(),
                childId = childId,
                categoryId = findOrAddCategory(childId, category, place.kind),
                customName = customName(name, builtInKey = null),
                illustrationKey = illustration,
                sortOrder = OWN_SORT_ORDER,
            ),
        )
        inventory.addLine(item, place.sizeKey, place.season)
    }

    /**
     * Changes an item of the parents' own, in all its sizes and seasons. Its lines stay as they are,
     * and so does a category that has nothing in it any more. Null if there is no such item, or no
     * longer.
     *
     * @param kind that of the item, for a new [category].
     */
    suspend fun changeOwnItem(
        itemId: String,
        name: String,
        category: ItemCategory,
        illustration: String,
        kind: InventoryKind,
    ): InventoryItemEntity? = writer.transaction {
        val item = itemDao.findById(itemId)
        if (item == null || item.sync.deletedAt != null) {
            null
        } else {
            require(item.builtInKey == null) { "Only the parents' own items can be changed" }
            val categoryId = findOrAddCategory(item.childId, category, kind)
            writer.update(tables.inventoryItems, itemId) {
                it.copy(
                    categoryId = categoryId,
                    customName = customName(name, builtInKey = null),
                    illustrationKey = illustration,
                )
            }
        }
    }

    /** The ID of the child's row for [category], which is created if need be. */
    private suspend fun findOrAddCategory(childId: String, category: ItemCategory, kind: InventoryKind): String =
        when (category) {
            is ItemCategory.BuiltIn -> addBuiltInCategory(childId, category.category).id
            is ItemCategory.Own -> category.id
            is ItemCategory.New -> createCategory(childId, kind, category.name).id
        }

    private suspend fun addBuiltInCategory(childId: String, category: CatalogueCategory): InventoryCategoryEntity =
        writer.add(
            tables.inventoryCategories,
            InventoryCategoryEntity(
                id = FixedIds.inventoryCategory(childId, category.key),
                childId = childId,
                kind = category.kind,
                builtInKey = category.key,
                sortOrder = category.sortOrder,
            ),
        )

    private suspend fun createCategory(childId: String, kind: InventoryKind, name: String): InventoryCategoryEntity =
        writer.add(
            tables.inventoryCategories,
            InventoryCategoryEntity(
                id = uuidV7(),
                childId = childId,
                kind = kind,
                customName = customName(name, builtInKey = null),
                sortOrder = OWN_SORT_ORDER,
            ),
        )

    /**
     * Gives an item another name, for this child only. Without a [name] a built-in item has its
     * standard name again; an own item has none, so that is refused.
     */
    suspend fun renameItem(itemId: String, name: String?): InventoryItemEntity? =
        writer.update(tables.inventoryItems, itemId) { it.copy(customName = customName(name, it.builtInKey)) }

    /** As [renameItem], for a category. */
    suspend fun renameCategory(categoryId: String, name: String?): InventoryCategoryEntity? =
        writer.update(tables.inventoryCategories, categoryId) {
            it.copy(customName = customName(name, it.builtInKey))
        }

    /** A note on one line (INV-10). Null or blank removes it. */
    suspend fun setLineNote(lineId: String, note: String?): InventoryLineEntity? =
        writer.update(tables.inventoryLines, lineId) { it.copy(note = note.trimmedOrNull()) }

    /**
     * Marks all clothes of these lines as neutral, or removes the mark: they are then suggested for younger
     * siblings whatever their gender (XFER-08). A line that is marked already keeps its number of neutral pieces.
     * Essentials have no mark. Returns the marks that the changed lines had before, by the ID of the line, for
     * [restoreMarks].
     */
    suspend fun setNeutral(lineIds: List<String>, isNeutral: Boolean): Map<String, NeutralMark> =
        changeMarks(lineIds) { line ->
            when {
                line.isNeutral == isNeutral -> line.neutralMark
                isNeutral -> NeutralMark.All
                else -> NeutralMark.None
            }
        }

    /** As [setNeutral], for [pieces] of what there is in one line: 0 removes the mark. */
    suspend fun setNeutralPieces(lineId: String, pieces: Int): Map<String, NeutralMark> =
        changeMarks(listOf(lineId)) { NeutralMark.of(pieces, it.haveCount) }

    /** Takes [setNeutral] or [setNeutralPieces] back. */
    suspend fun restoreMarks(before: Map<String, NeutralMark>) {
        changeMarks(before.keys) { before.getValue(it.id) }
    }

    private suspend fun changeMarks(
        lineIds: Collection<String>,
        markOf: (InventoryLineEntity) -> NeutralMark,
    ): Map<String, NeutralMark> = writer.transaction {
        val changed = mutableMapOf<String, NeutralMark>()
        for (id in lineIds) {
            val line = lineDao.findById(id) ?: continue
            val mark = markOf(line)
            if (line.place.kind != InventoryKind.CLOTHING || mark == line.neutralMark) continue
            if (writer.update(tables.inventoryLines, id) { it.withMark(mark) } != null) changed[id] = line.neutralMark
        }
        changed
    }

    /** The note on a category, the same in all sizes. Null or blank removes it. */
    suspend fun setCategoryNote(categoryId: String, note: String?): InventoryCategoryEntity? =
        writer.update(tables.inventoryCategories, categoryId) { it.copy(note = note.trimmedOrNull()) }

    /** Whether an item has lines in other sizes or seasons than [place]. */
    suspend fun isItemElsewhere(itemId: String, place: InventoryPlace): Boolean =
        lineDao.findByItem(itemId).any { it.place != place }

    /** Whether a category has lines in other sizes or seasons than [place]. */
    suspend fun isCategoryElsewhere(categoryId: String, place: InventoryPlace): Boolean =
        itemDao.observeByCategory(categoryId).first().any { isItemElsewhere(it.id, place) }

    /**
     * Removes the line of an item in [place]. The item keeps its name for the next time (B3).
     * Without a [place] the item goes as a whole, with its lines in all sizes and seasons: lines
     * left behind would all come back when the parents choose the item again.
     */
    suspend fun removeItem(itemId: String, place: InventoryPlace? = null): InventoryRemoval = writer.transaction {
        InventoryRemoval(
            itemIds = if (place == null) removeItems(listOf(itemId)) else emptyList(),
            lineIds = removeLines(listOf(itemId), place),
        )
    }

    /** Removes the lines of a category in [place]; without a [place] the category and all that is in it. */
    suspend fun removeCategory(categoryId: String, place: InventoryPlace? = null): InventoryRemoval {
        // Read before the transaction, since a Room Flow is not for use inside one.
        val itemIds = itemDao.observeByCategory(categoryId).first().map { it.id }
        return writer.transaction {
            InventoryRemoval(
                categoryIds = if (place == null && writer.remove(tables.inventoryCategories, categoryId)) {
                    listOf(categoryId)
                } else {
                    emptyList()
                },
                itemIds = if (place == null) removeItems(itemIds) else emptyList(),
                lineIds = removeLines(itemIds, place),
            )
        }
    }

    /** Only what was still there counts as removed, so that [undo] brings back nothing else. */
    private suspend fun removeItems(itemIds: List<String>): List<String> =
        itemIds.filter { writer.remove(tables.inventoryItems, it) }

    private suspend fun removeLines(itemIds: List<String>, place: InventoryPlace?): List<String> =
        itemIds.flatMap { lineDao.findByItem(it) }
            .filter { place == null || it.place == place }
            .map { it.id }
            .filter { writer.remove(tables.inventoryLines, it) }

    /** Brings back what [removal] removed, as it was, and nothing that had been removed before. */
    suspend fun undo(removal: InventoryRemoval) {
        writer.transaction {
            removal.categoryIds.forEach { writer.restore(tables.inventoryCategories, it) }
            removal.itemIds.forEach { writer.restore(tables.inventoryItems, it) }
            removal.lineIds.forEach { writer.restore(tables.inventoryLines, it) }
        }
    }

    private fun customName(name: String?, builtInKey: String?): String? {
        val customName = name.trimmedOrNull()
        require(customName != null || builtInKey != null) { "An own item or category needs a name" }
        return customName
    }

    private fun String?.trimmedOrNull(): String? = this?.trim()?.ifEmpty { null }

    private companion object {
        /** After everything from the catalogue, the oldest first. */
        const val OWN_SORT_ORDER = 1_000
    }
}
