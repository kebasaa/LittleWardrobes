package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.SizeOverrideEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.children.ageBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.domain.prediction.DatedHeight
import io.github.kebasaa.littlewardrobes.domain.prediction.DatedSize
import io.github.kebasaa.littlewardrobes.domain.prediction.LineCount
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeHistory
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePredictor
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Whether recording a clothing size that is worn since [date] ends this size "set by you". The only place
 * with this rule (work_plan.md Part F): the newer entry counts, as for heights and recorded sizes. With
 * `false` here, a size set by the parents would stay until they remove it.
 */
internal fun SizeOverrideEntity.isEndedBySizeFrom(date: LocalDate): Boolean = !validFrom.isAfter(date)

/**
 * Whether this size still counts beside the recorded sizes. [ClothingSizeRepository.create] removes the one
 * it ends; after a sync, the size recorded on the other phone can be the newer one as well.
 */
private fun SizeOverrideEntity.countsBeside(records: List<ClothingSizeRecordEntity>): Boolean =
    records.none { isEndedBySizeFrom(it.date) && it.sync.createdAt > sync.createdAt }

/** Which size a child wears now and which one comes next (PRED-02). */
data class SizeStatus(
    /** The size in use now: an estimate, unless [isSetByParents]. */
    val current: SizeSlot,
    /** The next size to prepare, however far away it is; null if none is foreseeable. */
    val next: SizeSlot?,
    /** Null for a child who has outgrown the largest size: [current] is the largest one then. */
    val prediction: SizePrediction?,
    /** The ages are corrected ones, counted from the due date of a child born early (GRO-07). */
    val byCorrectedAge: Boolean = false,
) {
    /** The parents set [current] themselves (PRED-06). */
    val isSetByParents: Boolean get() = prediction?.basis is SizeBasis.SetByParents
}

/** What setting or removing a size "set by you" changed, for [SizeRepository.undo]. */
class OverrideChange(val addedId: String?, val removedIds: List<String>)

/** Whether nobody has changed what the parents see of the line since it was [other]. */
private fun InventoryLineEntity.hasContentOf(other: InventoryLineEntity): Boolean =
    haveCount == other.haveCount && wantCount == other.wantCount && note == other.note &&
        neutralMark == other.neutralMark

/** What a yes to the question about an outgrown size changed, for [SizeRepository.undo]. */
class OutgrownChange(
    /** The new lines, as they were added. */
    val added: List<InventoryLineEntity>,
    val removedIds: List<String>,
    val edits: List<Edit>,
) {
    /** A line before and after the change. */
    class Edit(val before: InventoryLineEntity, val after: InventoryLineEntity)
}

/** The counts of a line as the prediction takes them. */
val InventoryLineDetails.count: LineCount
    get() = LineCount(line.sizeKey, line.season, categoryId, line.haveCount, line.wantCount)

/**
 * The size of each child: the prediction from everything that is recorded (work_plan.md B7), the size the
 * parents set in its place, and what they decide about a size that is outgrown. Every change is one
 * transaction and can be undone.
 */
class SizeRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val sizeSlots: Deferred<SizeSlots>,
    private val growthReference: Deferred<GrowthReference>,
    private val answers: OutgrownAnswerStore,
) {
    private val overrideDao = database.sizeOverrideDao()
    private val recordDao = database.clothingSizeRecordDao()
    private val lineDao = database.inventoryLineDao()

    /**
     * The size of a child on [today], calculated off the main thread, again whenever something about the
     * child's growth changes. Null if there is nothing to say: for an expected baby, or if there is no such
     * child.
     *
     * @param warningWeeks how far ahead "soon" reaches.
     */
    fun status(
        childId: String,
        today: LocalDate,
        warningWeeks: Int = SizePredictor.DEFAULT_WARNING_WEEKS,
    ): Flow<SizeStatus?> = combine(
        database.childDao().observeById(childId),
        database.measurementDao().observeByChild(childId),
        recordDao.observeByChild(childId),
        overrideDao.observeByChild(childId),
        database.pregnancyDao().observeOfChild(childId),
    ) { child, measurements, records, overrides, pregnancy ->
        child?.let {
            val basis = it.ageBasis(pregnancy?.dueDate)
            val history = historyOf(it, basis, today, measurements, records, overrides)
            history to (basis?.isCorrectedOn(today) == true)
        }
    }
        .distinctUntilChanged()
        .map { found ->
            found?.let { (history, byCorrectedAge) ->
                statusOf(history, today, warningWeeks)?.copy(byCorrectedAge = byCorrectedAge)
            }
        }
        .flowOn(Dispatchers.Default)

    /**
     * @param basis for a child born early, the prediction counts every age from the due date while the corrected age
     *   is used (GRO-07), from the birth on: it is compared with children of its corrected age, and what was measured
     *   or recorded before the due date counts too ([SizePredictor], "Born early"). Once the actual age counts again,
     *   the lengths from before the due date are left out: the child was short for its actual age then, which would
     *   make its growth since look faster than it is.
     */
    private fun historyOf(
        child: ChildEntity,
        basis: AgeBasis?,
        today: LocalDate,
        measurements: List<MeasurementEntity>,
        records: List<ClothingSizeRecordEntity>,
        overrides: List<SizeOverrideEntity>,
    ): SizeHistory {
        val isCorrectedNow = basis?.isCorrectedOn(today) == true
        val wasCorrected = basis?.isCorrected == true && !isCorrectedNow
        return SizeHistory(
            birthDate = basis?.startOn(today),
            gender = child.gender,
            referenceSex = child.referenceSex,
            birthLengthCm = child.birthLengthCm.takeUnless { wasCorrected },
            heights = measurements.filterNot { wasCorrected && basis?.isBeforeDueDate(it.date) == true }
                .map { DatedHeight(it.date, it.heightCm) },
            recordedSizes = records.map { DatedSize(it.date, it.sizeKey) },
            overrides = overrides.filter { it.countsBeside(records) }.map { DatedSize(it.validFrom, it.sizeKey) },
            bornOn = child.birthDate.takeIf { isCorrectedNow },
        )
    }

    private suspend fun statusOf(history: SizeHistory, today: LocalDate, warningWeeks: Int): SizeStatus? {
        val birthDate = history.bornOn ?: history.birthDate
        if (birthDate == null || birthDate.isAfter(today)) return null
        val slots = sizeSlots.await()
        val prediction = SizePredictor(slots, growthReference.await()).predict(history, today, warningWeeks)
        // Too tall or too old for the table: the largest size fits better than any other.
            ?: return SizeStatus(slots.all.last(), next = null, prediction = null)
        return SizeStatus(
            current = slots.all[slots.indexOf(prediction.currentSize)],
            next = prediction.next?.let { slots[it.sizeKey] },
            prediction = prediction,
        )
    }

    /**
     * The size on which the wardrobe and the form for a new clothing size open: the current one. An expected
     * baby counts as a newborn (work_plan.md B11). Reads what is stored now.
     */
    suspend fun startingSize(childId: String, today: LocalDate): SizeSlot {
        val status = status(childId, today).first()
        if (status != null) return status.current
        val slots = sizeSlots.await()
        val recorded = recordDao.observeByChild(childId).first().firstOrNull()?.sizeKey
        return recorded?.let { slots[it] } ?: slots.forAge(0) ?: slots.all.first()
    }

    /** The size "set by you" that counts now, null without one. */
    fun currentOverride(childId: String): Flow<SizeOverrideEntity?> =
        combine(overrideDao.observeByChild(childId), recordDao.observeByChild(childId)) { overrides, records ->
            overrides.firstOrNull { it.countsBeside(records) }
        }.distinctUntilChanged()

    /**
     * Sets the current size in place of the estimate, from [today] on (PRED-06). An earlier one is removed
     * (soft delete). Null if this size is set already.
     */
    suspend fun setOverride(childId: String, sizeKey: String, today: LocalDate): OverrideChange? {
        // Read before the transaction, since a Room Flow is not for use inside one.
        if (currentOverride(childId).first()?.sizeKey == sizeKey) return null
        val earlier = overrideDao.observeByChild(childId).first()
        return writer.transaction {
            val removed = removeOverrides(earlier)
            val added = writer.add(
                tables.sizeOverrides,
                SizeOverrideEntity(uuidV7(), childId, sizeKey, validFrom = today),
            )
            OverrideChange(added.id, removed)
        }
    }

    /** The estimate counts again. Null if there was nothing to remove. */
    suspend fun removeOverride(childId: String): OverrideChange? {
        val earlier = overrideDao.observeByChild(childId).first()
        val removed = writer.transaction { removeOverrides(earlier) }
        return if (removed.isEmpty()) null else OverrideChange(addedId = null, removed)
    }

    private suspend fun removeOverrides(overrides: List<SizeOverrideEntity>): List<String> =
        overrides.map { it.id }.filter { writer.remove(tables.sizeOverrides, it) }

    suspend fun undo(change: OverrideChange) {
        writer.transaction {
            change.addedId?.let { writer.remove(tables.sizeOverrides, it) }
            change.removedIds.forEach { writer.restore(tables.sizeOverrides, it) }
        }
    }

    /** The outgrown sizes not to ask about again on this phone (PRED-07). */
    fun answered(childId: String): Flow<Set<String>> = answers.answered(childId)

    suspend fun setAnswered(childId: String, sizeKey: String, isAnswered: Boolean) =
        answers.setAnswered(childId, sizeKey, isAnswered)

    /**
     * Moves what is still wanted in the size [from] to the size [to], in the same seasons. If an item is
     * there already, the larger number wanted counts, and the notes and the neutral mark are merged, as
     * between two children (work_plan.md B10). What the family has stays in [from], which then wants nothing
     * more.
     */
    suspend fun moveStillNeeded(childId: String, from: String, to: String): OutgrownChange {
        require(from != to) { "Nothing to move from $from to $to" }
        val lineIds = clothingIn(childId, from)
        val added = mutableListOf<InventoryLineEntity>()
        val removed = mutableListOf<String>()
        val edits = mutableListOf<OutgrownChange.Edit>()

        suspend fun edit(line: InventoryLineEntity, transform: (InventoryLineEntity) -> InventoryLineEntity) {
            val after = writer.update(tables.inventoryLines, line.id, transform)
            if (after != null && after != line) edits += OutgrownChange.Edit(line, after)
        }

        writer.transaction {
            for (id in lineIds) {
                val line = lineDao.findById(id) ?: continue
                val wanted = line.missingCount
                if (line.sync.deletedAt != null || wanted == 0) continue

                // Only the wish moves, not the pieces. It is neutral if all of them are.
                val wish = if (line.neutralMark.coversAll(line.haveCount)) NeutralMark.All else NeutralMark.None
                val existing = lineDao.findLive(line.itemId, to, line.season)
                if (existing == null) {
                    added += writer.add(
                        tables.inventoryLines,
                        InventoryLineEntity(
                            id = FixedIds.inventoryLine(line.itemId, to, line.season?.name),
                            childId = line.childId,
                            itemId = line.itemId,
                            sizeKey = to,
                            season = line.season,
                            haveCount = 0,
                            wantCount = wanted,
                            note = line.note,
                        ).withMark(wish),
                    )
                } else {
                    edit(existing) {
                        it.copy(
                            wantCount = maxOf(it.wantCount, wanted),
                            note = joinedNotes(it.note, line.note),
                        ).withMark(it.neutralMark.together(it.haveCount, wish, otherHave = 0))
                    }
                }
                if (line.haveCount > 0) {
                    edit(line) { it.copy(wantCount = it.haveCount) }
                } else if (writer.remove(tables.inventoryLines, id)) {
                    removed += id
                }
            }
        }
        return OutgrownChange(added, removed, edits)
    }

    /** Takes all clothes of a size out of a child's wardrobe (soft delete). */
    suspend fun removeSize(childId: String, sizeKey: String): OutgrownChange {
        val lineIds = clothingIn(childId, sizeKey)
        val removed = writer.transaction { lineIds.filter { writer.remove(tables.inventoryLines, it) } }
        return OutgrownChange(added = emptyList(), removedIds = removed, edits = emptyList())
    }

    /** Brings back what [change] changed, but no number, note or mark that was changed again since. */
    suspend fun undo(change: OutgrownChange) {
        writer.transaction {
            for (added in change.added) {
                val now = lineDao.findById(added.id) ?: continue
                if (now.hasContentOf(added)) {
                    writer.remove(tables.inventoryLines, added.id)
                } else {
                    // It has been used since, so it stays, but it wants no more than there is.
                    writer.update(tables.inventoryLines, added.id) {
                        if (it.wantCount == added.wantCount) it.copy(wantCount = it.haveCount) else it
                    }
                }
            }
            change.removedIds.forEach { writer.restore(tables.inventoryLines, it) }
            change.edits.forEach { edit ->
                writer.update(tables.inventoryLines, edit.before.id) { now ->
                    now.copy(
                        wantCount = if (now.wantCount == edit.after.wantCount) edit.before.wantCount else now.wantCount,
                        note = if (now.note == edit.after.note) edit.before.note else now.note,
                    ).withMark(
                        // Only a merge changes the mark, and that is taken back.
                        if (edit.before.neutralMark == edit.after.neutralMark) {
                            now.neutralMark
                        } else {
                            edit.before.neutralMark
                        },
                    )
                }
            }
        }
    }

    /** The IDs of the lines that the parents see in a size. Not for use inside a transaction. */
    private suspend fun clothingIn(childId: String, sizeKey: String): List<String> =
        lineDao.observeByKind(childId, InventoryKind.CLOTHING).first()
            .map { it.line }
            .filter { it.sizeKey == sizeKey }
            .map { it.id }

    private fun joinedNotes(first: String?, second: String?): String? = when {
        second.isNullOrBlank() || first == second -> first
        first.isNullOrBlank() -> second
        else -> "$first\n$second"
    }
}
