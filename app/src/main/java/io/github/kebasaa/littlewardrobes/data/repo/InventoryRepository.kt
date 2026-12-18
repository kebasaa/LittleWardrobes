package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** How many pieces are still needed (INV-06). Having more than wanted needs nothing. */
val InventoryLineEntity.missingCount: Int get() = (wantCount - haveCount).coerceAtLeast(0)

/** The neutral mark (XFER-08). */
val InventoryLineEntity.neutralMark: NeutralMark
    get() = if (isNeutral) NeutralMark(isMarked = true, count = neutralCount) else NeutralMark.None

internal fun InventoryLineEntity.withMark(mark: NeutralMark): InventoryLineEntity =
    copy(isNeutral = mark.isMarked, neutralCount = mark.count)

/**
 * What a child has and what is wanted (work_plan.md B3): the lines of the clothing and the
 * essentials. Works the same for an expected baby. Categories and items are added by WP-2.4.
 */
class InventoryRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) {
    private val lineDao = database.inventoryLineDao()

    /** The clothing in one size and season, in display order. */
    fun clothing(childId: String, sizeKey: String, season: Season): Flow<List<InventoryLineDetails>> =
        lineDao.observeBySizeAndSeason(childId, sizeKey, season)

    /** All essentials, or the clothing of all sizes, in display order. */
    fun lines(childId: String, kind: InventoryKind): Flow<List<InventoryLineDetails>> =
        lineDao.observeByKind(childId, kind)

    /** The lines of which there are fewer than wanted (INV-06), in display order. */
    fun stillNeeded(childId: String, kind: InventoryKind): Flow<List<InventoryLineDetails>> =
        lineDao.observeStillNeeded(childId, kind)

    /** The sizes and seasons with clothing, with how many pieces are missing in each. */
    fun sections(childId: String): Flow<List<InventorySection>> = lineDao.observeSections(childId)

    /** The latest size the parents recorded, null if they recorded none. */
    fun recordedSize(childId: String): Flow<String?> = database.clothingSizeRecordDao().observeByChild(childId)
        .map { records -> records.firstOrNull()?.sizeKey }
        .distinctUntilChanged()

    /**
     * Adds [by] to the number the parents have, never going below 0. The number is changed inside
     * the transaction, so quick taps add up whatever the screen shows at that moment.
     */
    suspend fun changeHave(lineId: String, by: Int): InventoryLineEntity? =
        writer.update(tables.inventoryLines, lineId) {
            it.copy(haveCount = (it.haveCount + by).coerceAtLeast(0))
        }

    /** Adds [by] to the number the parents want, as [changeHave] does. */
    suspend fun changeWant(lineId: String, by: Int): InventoryLineEntity? =
        writer.update(tables.inventoryLines, lineId) {
            it.copy(wantCount = (it.wantCount + by).coerceAtLeast(0))
        }

    /**
     * Adds a line for [item]: clothing with a size and a season, an essential with neither. There
     * is only one line for each item, size and season: if it is there already, it is returned
     * unchanged, and if it was removed, it comes back with the new counts.
     */
    suspend fun addLine(
        item: InventoryItemEntity,
        sizeKey: String?,
        season: Season?,
        have: Int = 0,
        want: Int = 0,
        note: String? = null,
    ): InventoryLineEntity {
        require((sizeKey == null) == (season == null)) { "Clothing has a size and a season, an essential neither" }
        require(have >= 0 && want >= 0) { "Counts cannot be negative" }
        return writer.add(
            tables.inventoryLines,
            InventoryLineEntity(
                id = FixedIds.inventoryLine(item.id, sizeKey, season?.name),
                childId = item.childId,
                itemId = item.id,
                sizeKey = sizeKey,
                season = season,
                haveCount = have,
                wantCount = want,
                note = note,
            ),
        )
    }
}
