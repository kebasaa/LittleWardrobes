package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.domain.transfer.LineChange
import io.github.kebasaa.littlewardrobes.domain.transfer.TransferPlan
import io.github.kebasaa.littlewardrobes.domain.transfer.Wardrobe
import io.github.kebasaa.littlewardrobes.domain.transfer.WardrobeCategory
import io.github.kebasaa.littlewardrobes.domain.transfer.WardrobeItem
import io.github.kebasaa.littlewardrobes.domain.transfer.WardrobeLine
import io.github.kebasaa.littlewardrobes.domain.transfer.planTransfer
import io.github.kebasaa.littlewardrobes.domain.transfer.receivedCategoryId
import io.github.kebasaa.littlewardrobes.domain.transfer.receivedItemId
import io.github.kebasaa.littlewardrobes.domain.transfer.scopeOf
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A copy or move that was made, for [TransferRepository.undo]. */
class CompletedTransfer internal constructor(
    val mode: TransferMode,
    val plan: TransferPlan,
    /** The ID of its entry in the history. */
    val historyId: String,
)

/**
 * Copies and moves clothes and essentials from one child to another, also to or from an expected baby
 * (work_plan.md B10 "Copy and move", XFER). What changes is worked out by [planTransfer]; this class
 * reads what it needs and stores the result.
 *
 * @param bornChildren the children who can receive something, as in the selection of the profiles.
 */
class TransferRepository(
    database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val children: ChildRepository,
    private val bornChildren: Flow<List<ChildProfile>>,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val childDao = database.childDao()
    private val pregnancyDao = database.pregnancyDao()
    private val categoryDao = database.inventoryCategoryDao()
    private val itemDao = database.inventoryItemDao()
    private val lineDao = database.inventoryLineDao()

    /** Everybody who can receive something from a child: the other children, then the expected babies. */
    fun receivers(fromChildId: String): Flow<List<ChildProfile>> =
        combine(bornChildren, expectedBabies()) { born, expected ->
            (born + expected).filter { it.child.id != fromChildId }
        }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun expectedBabies(): Flow<List<ChildProfile>> {
        val withPictures = childDao.observeExpectedBabies().flatMapLatest { babies ->
            if (babies.isEmpty()) {
                flowOf(emptyList<ChildProfile>())
            } else {
                combine(babies.map { baby -> children.picture(baby.id).map { ChildProfile(baby, it) } }) { it.toList() }
            }
        }
        return combine(withPictures, children.numbers) { babies, numbers ->
            babies.map { it.copy(number = numbers[it.child.id]) }
        }
    }

    /** What a child has, for `planTransfer`: clothing, essentials and shoes (INV-12). */
    fun wardrobe(childId: String): Flow<Wardrobe> = combine(
        combine(
            categoryDao.observeByChild(childId, InventoryKind.CLOTHING),
            categoryDao.observeByChild(childId, InventoryKind.ESSENTIAL),
            categoryDao.observeByChild(childId, InventoryKind.SHOES),
        ) { clothing, essentials, shoes -> clothing + essentials + shoes },
        itemDao.observeByChild(childId),
        combine(
            lineDao.observeByKind(childId, InventoryKind.CLOTHING),
            lineDao.observeByKind(childId, InventoryKind.ESSENTIAL),
            lineDao.observeByKind(childId, InventoryKind.SHOES),
        ) { clothes, others, shoes -> clothes + others + shoes },
    ) { categories, items, lines ->
        Wardrobe(
            childId = childId,
            categories = categories.map { it.toWardrobe() },
            items = items.map { it.toWardrobe() },
            lines = lines.map { details: InventoryLineDetails -> details.line.toWardrobe() },
        )
    }.distinctUntilChanged()

    /**
     * Copies or moves the lines with these [lineIds], all in one transaction and with one entry in the
     * history (XFER-07). Everything is read again inside it, so that a change that a sync has made since
     * the preview is kept. Lines that are gone by then are left out.
     *
     * With [neutralOnly], a line with neutral and other pieces gives only the neutral ones, and the others stay with
     * the first child also if they are moved (XFER-08).
     *
     * Null, and nothing has changed, if none is left or if the other child cannot receive anything any
     * more, e.g. because it was archived on another phone.
     */
    suspend fun transfer(
        fromChildId: String,
        toChildId: String,
        lineIds: Set<String>,
        mode: TransferMode,
        neutralOnly: Boolean = false,
    ): CompletedTransfer? {
        // Before the transaction, since a Room Flow is not for use inside one. It gives the IDs to read.
        val sourceBefore = wardrobe(fromChildId).first()
        val targetBefore = wardrobe(toChildId).first()
        return writer.transaction {
            val source = readAgain(sourceBefore)
            val target = readAgain(
                targetBefore,
                otherCategoryIds = source.categories.map { receivedCategoryId(toChildId, it) },
                otherItemIds = source.items.map { receivedItemId(toChildId, it) },
            )
            val plan = planTransfer(source, lineIds, target, neutralOnly)
            if (plan.lines.isEmpty() || !canReceive(toChildId)) {
                null
            } else {
                plan.categories.forEach { store(it.after, toChildId) }
                plan.items.forEach { store(it.after, toChildId) }
                plan.lines.forEach { store(it.after, toChildId) }
                if (mode == TransferMode.MOVE) {
                    plan.lines.forEach { change ->
                        val rest = change.rest
                        if (rest == null) {
                            writer.remove(tables.inventoryLines, change.source.id)
                        } else {
                            store(rest.after, fromChildId)
                        }
                    }
                }
                val entry = writer.add(
                    tables.inventoryTransfers,
                    InventoryTransferEntity(
                        id = uuidV7(),
                        fromChildId = fromChildId,
                        toChildId = toChildId,
                        mode = mode,
                        date = today(),
                        scope = source.scopeOf(
                            lineIds = plan.lines.map { it.source.id }.toSet(),
                            neutralOnlyIds = plan.lines.filter { it.rest != null }.map { it.source.id }.toSet(),
                        ).toJson(),
                        lineCount = plan.lines.size,
                    ),
                )
                CompletedTransfer(mode, plan, entry.id)
            }
        }
    }

    /**
     * Puts both children's inventories back to what they were before [transfer]: merged lines have their
     * old numbers and notes again, and what was created goes, unless it is in use by now.
     *
     * A line that was changed since, by a sync with the other parent's phone, is left alone, since
     * taking it back would lose that change. If it was moved, it then stays with the receiving child
     * only. The same goes for a changed rest of a line of which only the neutral pieces were moved. Returns how
     * many such lines there are.
     *
     * The entry in the history stays, since nothing is ever removed from it (XFER-07).
     */
    suspend fun undo(transfer: CompletedTransfer): Int {
        val plan = transfer.plan
        val itemsByCategory = plan.categories.associate { (_, category) ->
            category.id to itemDao.observeByCategory(category.id).first().map { it.id }
        }
        return writer.transaction {
            var leftAlone = 0
            for (change in plan.lines.asReversed()) {
                val rest = change.rest.takeIf { transfer.mode == TransferMode.MOVE }
                val restNow = rest?.let { liveLine(it.after.id) }
                when {
                    rest != null && restNow?.toWardrobe() != rest.after -> leftAlone++
                    !undo(change) -> leftAlone++
                    rest != null && restNow != null -> store(checkNotNull(rest.before), restNow.childId)
                    transfer.mode == TransferMode.MOVE -> writer.restore(tables.inventoryLines, change.source.id)
                }
            }
            for ((before, after) in plan.items.asReversed()) {
                val now = liveItem(after.id)?.toWardrobe()
                when {
                    now != after -> Unit
                    before != null -> store(before, checkNotNull(itemDao.findById(after.id)).childId)
                    lineDao.findByItem(after.id).isEmpty() -> writer.remove(tables.inventoryItems, after.id)
                }
            }
            for ((before, after) in plan.categories.asReversed()) {
                val now = liveCategory(after.id)?.toWardrobe()
                when {
                    now != after -> Unit
                    before != null -> store(before, checkNotNull(categoryDao.findById(after.id)).childId)
                    itemsByCategory.getValue(after.id).none { liveItem(it)?.categoryId == after.id } ->
                        writer.remove(tables.inventoryCategories, after.id)
                }
            }
            leftAlone
        }
    }

    /** Returns false if the line was changed since and stays as it is. */
    private suspend fun undo(change: LineChange): Boolean {
        val now = lineDao.findById(change.after.id)
        val before = change.before
        return when {
            // Removed since: there is nothing left to take back.
            now == null || now.sync.deletedAt != null -> true
            now.toWardrobe() != change.after -> false
            before == null -> writer.remove(tables.inventoryLines, change.after.id)
            else -> {
                store(before, now.childId)
                true
            }
        }
    }

    private suspend fun canReceive(childId: String): Boolean {
        val child = childDao.findById(childId)
        if (child == null || child.sync.deletedAt != null || child.archivedAt != null) return false
        if (child.birthDate != null) return true
        val pregnancy = child.pregnancyId?.let { pregnancyDao.findById(it) }
        return pregnancy != null && pregnancy.sync.deletedAt == null && pregnancy.status == PregnancyStatus.ONGOING
    }

    /**
     * [wardrobe] as it is now, inside a transaction: the rows it has and, if they exist, the others.
     */
    private suspend fun readAgain(
        wardrobe: Wardrobe,
        otherCategoryIds: List<String> = emptyList(),
        otherItemIds: List<String> = emptyList(),
    ): Wardrobe {
        val items = (wardrobe.items.map { it.id } + otherItemIds).distinct().mapNotNull { liveItem(it) }
        return Wardrobe(
            childId = wardrobe.childId,
            categories = (wardrobe.categories.map { it.id } + otherCategoryIds).distinct()
                .mapNotNull { liveCategory(it)?.toWardrobe() },
            items = items.map { it.toWardrobe() },
            lines = items.flatMap { lineDao.findByItem(it.id) }.map { it.toWardrobe() },
        )
    }

    private suspend fun liveCategory(id: String): InventoryCategoryEntity? =
        categoryDao.findById(id)?.takeIf { it.sync.deletedAt == null }

    private suspend fun liveItem(id: String): InventoryItemEntity? =
        itemDao.findById(id)?.takeIf { it.sync.deletedAt == null }

    private suspend fun liveLine(id: String): InventoryLineEntity? =
        lineDao.findById(id)?.takeIf { it.sync.deletedAt == null }

    // A row that was removed before comes back with `add`, with the new values and not with its old
    // ones. `add` leaves a row that is there as it is, so `update` gives it its values; it writes nothing
    // if they are right already.

    private suspend fun store(category: WardrobeCategory, childId: String) {
        writer.add(
            tables.inventoryCategories,
            InventoryCategoryEntity(
                id = category.id,
                childId = childId,
                kind = category.kind,
                builtInKey = category.builtInKey,
                customName = category.name,
                note = category.note,
                sortOrder = category.sortOrder,
            ),
        )
        writer.update(tables.inventoryCategories, category.id) {
            it.copy(customName = category.name, note = category.note)
        }
    }

    private suspend fun store(item: WardrobeItem, childId: String) {
        writer.add(
            tables.inventoryItems,
            InventoryItemEntity(
                id = item.id,
                childId = childId,
                categoryId = item.categoryId,
                builtInKey = item.builtInKey,
                customName = item.name,
                illustrationKey = item.illustration,
                sortOrder = item.sortOrder,
            ),
        )
        writer.update(tables.inventoryItems, item.id) {
            it.copy(categoryId = item.categoryId, customName = item.name)
        }
    }

    private suspend fun store(line: WardrobeLine, childId: String) {
        writer.add(
            tables.inventoryLines,
            InventoryLineEntity(
                id = line.id,
                childId = childId,
                itemId = line.itemId,
                sizeKey = line.sizeKey,
                season = line.season,
                haveCount = line.have,
                wantCount = line.want,
                note = line.note,
            ).withMark(line.neutral),
        )
        writer.update(tables.inventoryLines, line.id) {
            it.copy(haveCount = line.have, wantCount = line.want, note = line.note).withMark(line.neutral)
        }
    }
}

private fun InventoryCategoryEntity.toWardrobe() =
    WardrobeCategory(id, kind, builtInKey, customName, note, sortOrder)

private fun InventoryItemEntity.toWardrobe() =
    WardrobeItem(id, categoryId, builtInKey, customName, illustrationKey, sortOrder)

private fun InventoryLineEntity.toWardrobe() =
    WardrobeLine(id, itemId, sizeKey, season, haveCount, wantCount, note, neutralMark)
