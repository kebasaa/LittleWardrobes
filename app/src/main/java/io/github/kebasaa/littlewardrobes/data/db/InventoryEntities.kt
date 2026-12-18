@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * A category in one child's inventory (work_plan.md B3). A built-in one has the ID
 * `FixedIds.inventoryCategory(childId, builtInKey)`, a custom one a random ID.
 */
@Serializable
@Entity(
    tableName = Tables.INVENTORY_CATEGORY,
    indices = [Index("childId", "deletedAt")],
)
data class InventoryCategoryEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val kind: InventoryKind,
    /** The key in the catalogue, null for a custom category. */
    val builtInKey: String? = null,
    /** Null: the name from the catalogue. */
    val customName: String? = null,
    val note: String? = null,
    val sortOrder: Int = 0,
    val archivedAt: Instant? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<InventoryCategoryEntity> {
    override fun withSync(sync: SyncMeta): InventoryCategoryEntity = copy(sync = sync)
}

/**
 * An item in one child's inventory, for all sizes and seasons. A built-in one has the ID
 * `FixedIds.inventoryItem(childId, builtInKey)`, a custom one a random ID. It is shown only where
 * it has a live [InventoryLineEntity].
 */
@Serializable
@Entity(
    tableName = Tables.INVENTORY_ITEM,
    indices = [Index("childId", "deletedAt"), Index("categoryId", "deletedAt")],
)
data class InventoryItemEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val categoryId: String,
    /** The key in the catalogue, null for a custom item. */
    val builtInKey: String? = null,
    /** Null: the name from the catalogue. */
    val customName: String? = null,
    /** Drawable name. */
    val illustrationKey: String,
    val sortOrder: Int = 0,
    val archivedAt: Instant? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<InventoryItemEntity> {
    override fun withSync(sync: SyncMeta): InventoryItemEntity = copy(sync = sync)
}

/**
 * How many of an item the parents have and want, in a size and season (INV-05).
 *
 * The [id] is `FixedIds.inventoryLine(itemId, sizeKey, season?.name)`, so there is one row for
 * each combination. [itemId], [sizeKey] and [season] therefore never change: to put clothes into
 * another season, remove the line and add one there.
 */
@Serializable
@Entity(
    tableName = Tables.INVENTORY_LINE,
    indices = [Index("childId", "deletedAt"), Index("itemId", "sizeKey", "season")],
)
data class InventoryLineEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val itemId: String,
    /** A size slot, e.g. `eu68`. Null for essentials. */
    val sizeKey: String? = null,
    /** Null for essentials. */
    val season: Season? = null,
    val haveCount: Int = 0,
    val wantCount: Int = 0,
    val note: String? = null,
    /** The parents marked these clothes as neutral, so they are suggested for girls and boys (XFER-08). */
    val isNeutral: Boolean = false,
    /** How many of the pieces are neutral; null for all of them. Means nothing without [isNeutral]. Since version 2. */
    val neutralCount: Int? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<InventoryLineEntity> {
    override fun withSync(sync: SyncMeta): InventoryLineEntity = copy(sync = sync)
}

/** One copy or move between two children (XFER-07). Never changed or removed. */
@Serializable
@Entity(
    tableName = Tables.INVENTORY_TRANSFER,
    indices = [
        Index("fromChildId", "deletedAt", "date"),
        Index("toChildId", "deletedAt", "date"),
    ],
)
data class InventoryTransferEntity(
    @PrimaryKey override val id: String,
    val fromChildId: String,
    val toChildId: String,
    val mode: TransferMode,
    val date: LocalDate,
    /** JSON summary of the selection: sizes, seasons, categories, items. */
    val scope: String,
    val lineCount: Int,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<InventoryTransferEntity> {
    override fun withSync(sync: SyncMeta): InventoryTransferEntity = copy(sync = sync)
}
