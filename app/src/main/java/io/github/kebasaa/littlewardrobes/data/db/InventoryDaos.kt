package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryCategoryDao : SyncedDao<InventoryCategoryEntity> {
    @Query("SELECT * FROM InventoryCategory WHERE id = :id")
    override suspend fun findById(id: String): InventoryCategoryEntity?

    @Query("SELECT * FROM InventoryCategory WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<InventoryCategoryEntity?>

    /** Also the archived ones and those without lines. */
    @Query(
        """
        SELECT * FROM InventoryCategory
        WHERE childId = :childId AND kind = :kind AND deletedAt IS NULL
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeByChild(childId: String, kind: InventoryKind): Flow<List<InventoryCategoryEntity>>

    /** Removed categories that hide a live line of a live item, see [InventoryItemDao.findRemovedWithLines]. */
    @Query(
        """
        SELECT * FROM InventoryCategory AS category
        WHERE category.deletedAt IS NOT NULL AND EXISTS (
            SELECT 1 FROM InventoryItem AS item
            JOIN InventoryLine AS line ON line.itemId = item.id
            WHERE item.categoryId = category.id AND item.deletedAt IS NULL AND line.deletedAt IS NULL
        )
        """,
    )
    suspend fun findRemovedWithLines(): List<InventoryCategoryEntity>
}

@Dao
interface InventoryItemDao : SyncedDao<InventoryItemEntity> {
    @Query("SELECT * FROM InventoryItem WHERE id = :id")
    override suspend fun findById(id: String): InventoryItemEntity?

    @Query("SELECT * FROM InventoryItem WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<InventoryItemEntity?>

    /** Also the archived ones and those without lines. */
    @Query("SELECT * FROM InventoryItem WHERE childId = :childId AND deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeByChild(childId: String): Flow<List<InventoryItemEntity>>

    /** Also the archived ones and those without lines. */
    @Query(
        """
        SELECT * FROM InventoryItem
        WHERE categoryId = :categoryId AND deletedAt IS NULL
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeByCategory(categoryId: String): Flow<List<InventoryItemEntity>>

    /**
     * Removed items that hide a live line. An item is always removed with its lines, so this happens only if
     * another phone changed or added one later. To be restored after a merge.
     */
    @Query(
        """
        SELECT * FROM InventoryItem AS item
        WHERE item.deletedAt IS NOT NULL
            AND EXISTS (SELECT 1 FROM InventoryLine AS line WHERE line.itemId = item.id AND line.deletedAt IS NULL)
        """,
    )
    suspend fun findRemovedWithLines(): List<InventoryItemEntity>
}

/**
 * A line with what is needed to show it. Its name is [itemCustomName], else the catalogue's name of
 * [itemBuiltInKey]; the same for the category.
 */
data class InventoryLineDetails(
    @Embedded val line: InventoryLineEntity,
    val itemBuiltInKey: String?,
    val itemCustomName: String?,
    val illustrationKey: String,
    val itemSortOrder: Int,
    val categoryId: String,
    val categoryKind: InventoryKind,
    val categoryBuiltInKey: String?,
    val categoryCustomName: String?,
    val categoryNote: String?,
    val categorySortOrder: Int,
)

/** The lines of one size and season together, for the size selector and the season tabs. */
data class InventorySection(
    val sizeKey: String,
    val season: Season,
    val lineCount: Int,
    /** How many pieces are still needed, over all lines. */
    val missingCount: Int,
)

/** Live lines with their live item and category; each query adds its conditions and the order. */
private const val SELECT_LINES = """
    SELECT line.*,
        item.builtInKey AS itemBuiltInKey,
        item.customName AS itemCustomName,
        item.illustrationKey AS illustrationKey,
        item.sortOrder AS itemSortOrder,
        category.id AS categoryId,
        category.kind AS categoryKind,
        category.builtInKey AS categoryBuiltInKey,
        category.customName AS categoryCustomName,
        category.note AS categoryNote,
        category.sortOrder AS categorySortOrder
    FROM InventoryLine AS line
    JOIN InventoryItem AS item ON item.id = line.itemId
    JOIN InventoryCategory AS category ON category.id = item.categoryId
    WHERE line.deletedAt IS NULL
        AND item.deletedAt IS NULL AND item.archivedAt IS NULL
        AND category.deletedAt IS NULL AND category.archivedAt IS NULL
"""

/** By category, then by item. Sizes have no order in SQL: sort them with `SizeSlots`. */
private const val IN_DISPLAY_ORDER = """
    ORDER BY category.sortOrder, category.createdAt, item.sortOrder, item.createdAt, line.createdAt
"""

@Dao
interface InventoryLineDao : SyncedDao<InventoryLineEntity> {
    @Query("SELECT * FROM InventoryLine WHERE id = :id")
    override suspend fun findById(id: String): InventoryLineEntity?

    @Query("SELECT * FROM InventoryLine WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<InventoryLineEntity?>

    /**
     * The live line of an item for a size and season (null for essentials), if there is one. There
     * can be only one, since the ID is made from the three.
     */
    @Query(
        """
        SELECT * FROM InventoryLine
        WHERE itemId = :itemId AND sizeKey IS :sizeKey AND season IS :season AND deletedAt IS NULL
        """,
    )
    suspend fun findLive(itemId: String, sizeKey: String?, season: Season?): InventoryLineEntity?

    /** All live lines of an item, to remove them together with it. */
    @Query("SELECT * FROM InventoryLine WHERE itemId = :itemId AND deletedAt IS NULL ORDER BY createdAt")
    suspend fun findByItem(itemId: String): List<InventoryLineEntity>

    /** A child's clothing in one size and season. */
    @Query(
        SELECT_LINES +
            "AND line.childId = :childId AND line.sizeKey = :sizeKey AND line.season = :season" +
            IN_DISPLAY_ORDER,
    )
    fun observeBySizeAndSeason(childId: String, sizeKey: String, season: Season): Flow<List<InventoryLineDetails>>

    /** Everything a child has of one kind: all essentials, or the clothing of all sizes. */
    @Query(SELECT_LINES + "AND line.childId = :childId AND category.kind = :kind" + IN_DISPLAY_ORDER)
    fun observeByKind(childId: String, kind: InventoryKind): Flow<List<InventoryLineDetails>>

    /** The lines of one category, clothing (all sizes) or essentials. */
    @Query(SELECT_LINES + "AND item.categoryId = :categoryId" + IN_DISPLAY_ORDER)
    fun observeByCategory(categoryId: String): Flow<List<InventoryLineDetails>>

    /** The lines of which the parents have fewer than they want (INV-06). */
    @Query(
        SELECT_LINES +
            "AND line.childId = :childId AND category.kind = :kind AND line.haveCount < line.wantCount" +
            IN_DISPLAY_ORDER,
    )
    fun observeStillNeeded(childId: String, kind: InventoryKind): Flow<List<InventoryLineDetails>>

    /** The sizes and seasons in which a child has lines, in no particular order. */
    @Query(
        """
        SELECT line.sizeKey AS sizeKey, line.season AS season, COUNT(*) AS lineCount,
            SUM(MAX(line.wantCount - line.haveCount, 0)) AS missingCount
        FROM InventoryLine AS line
        JOIN InventoryItem AS item ON item.id = line.itemId
        JOIN InventoryCategory AS category ON category.id = item.categoryId
        WHERE line.childId = :childId AND line.deletedAt IS NULL
            AND item.deletedAt IS NULL AND item.archivedAt IS NULL
            AND category.deletedAt IS NULL AND category.archivedAt IS NULL
            AND line.sizeKey IS NOT NULL AND line.season IS NOT NULL
        GROUP BY line.sizeKey, line.season
        """,
    )
    fun observeSections(childId: String): Flow<List<InventorySection>>
}

@Dao
interface InventoryTransferDao : SyncedDao<InventoryTransferEntity> {
    @Query("SELECT * FROM InventoryTransfer WHERE id = :id")
    override suspend fun findById(id: String): InventoryTransferEntity?

    @Query("SELECT * FROM InventoryTransfer WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<InventoryTransferEntity?>

    /** Copies and moves from or to a child, newest first. */
    @Query(
        """
        SELECT * FROM InventoryTransfer
        WHERE (fromChildId = :childId OR toChildId = :childId) AND deletedAt IS NULL
        ORDER BY date DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<InventoryTransferEntity>>
}
