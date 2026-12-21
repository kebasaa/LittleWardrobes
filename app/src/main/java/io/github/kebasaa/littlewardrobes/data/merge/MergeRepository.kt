package io.github.kebasaa.littlewardrobes.data.merge

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChangeLogEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.merge.FieldConflict
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.domain.merge.MergedRow
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import io.github.kebasaa.littlewardrobes.domain.merge.mergeRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive

/**
 * Puts rows from another phone or from a file into the database (work_plan.md B8 "Merge"). How two versions of
 * a row are merged is in `domain/merge`; here is what concerns several rows.
 *
 * - Sync with a phone: [apply] for each `ChangeBatch` of its [ChangeSource], then [finish] once.
 * - Import of a file: [preview], then [importRows]. [rowsOf] reads the rows from its database.
 *
 * All rows have to be of the version of the schema that this app has. Otherwise a
 * [kotlinx.serialization.SerializationException] or [IllegalArgumentException] is thrown and nothing is stored.
 *
 * The rows keep the timestamps of the phones that changed them, also in `ChangeLog`. What another phone deleted
 * for good stays here until the user has answered, see [DeletionQuestionRepository]; what was deleted on this
 * phone does not come back by a sync.
 */
class MergeRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val clock: HlcClock,
    private val pregnancies: PregnancyRepository,
) {
    private val tableByName = tables.all.associateBy { it.name }
    private val changeLog = database.changeLogDao()
    private val conflicts = database.syncConflictDao()

    /** Stores a part of the changes of another phone, all or nothing. Applying it again changes nothing. */
    suspend fun apply(batch: ChangeBatch): MergeReport = database.withTransaction {
        val plan = plan(inThisHousehold(batch.rows), isFile = false, bringBackDeleted = false)
        store(plan)
        batch.erased.forEach { noteDeletion(it) }
        plan.report()
    }

    /**
     * To be called once **all** changes of the other phone have arrived, and not after each part: it looks at
     * several rows together, and some may be missing until then. What it corrects are changes of this phone; the
     * other one comes to the same result.
     */
    suspend fun finish() {
        database.withTransaction {
            database.pregnancyDao().findIds().forEach {
                pregnancies.alignBabies(it)
                countBornBabies(it)
            }
            joinDuplicateLinks()
            database.mediaAssetDao().findRemovedInUse().forEach { writer.restore(tables.mediaAssets, it.id) }
            // The categories last: they come back with an item that has.
            database.inventoryItemDao().findRemovedWithLines().forEach { writer.restore(tables.inventoryItems, it.id) }
            database.inventoryCategoryDao().findRemovedWithLines()
                .forEach { writer.restore(tables.inventoryCategories, it.id) }
        }
    }

    /** What [importRows] would do. Writes nothing. */
    suspend fun preview(rows: List<TableRow>, bringBackDeleted: Boolean = false): MergeReport =
        database.withTransaction { plan(fromFile(rows), isFile = true, bringBackDeleted = bringBackDeleted).report() }

    /**
     * Merges the rows of a file into what is here, or into an empty database, all or nothing. The paired phones
     * of the file are left out, since trust cannot be imported, and so is its household if there is one here.
     *
     * @param bringBackDeleted whether children and pregnancies that were deleted for good on this phone come back
     *   ([MergeReport.deletedHere]). The other rows are imported either way.
     */
    suspend fun importRows(rows: List<TableRow>, bringBackDeleted: Boolean = false): MergeReport =
        database.withTransaction {
            val plan = plan(fromFile(rows), isFile = true, bringBackDeleted = bringBackDeleted)
            store(plan)
            finish()
            plan.report()
        }

    /** @property mine null if the row is new here. */
    private class PlannedRow(val incoming: SentRow, val mine: RowVersion?, val merged: MergedRow)

    private class Plan(val rows: List<PlannedRow>, val deletedHere: List<RowKey>) {
        fun report() = MergeReport(
            added = rows.filter { it.mine == null && it.merged.row.deletedAt == null }.map { it.incoming.key },
            changed = rows.filter { it.mine != null && !it.merged.row.looksLike(it.mine) }.map { it.incoming.key },
            conflicts = rows.flatMap { planned ->
                planned.merged.conflicts.map { RowConflict(planned.incoming.key, it) }
            },
            deletedHere = deletedHere,
        )
    }

    private fun tableOf(name: String): SyncedTable<*> = requireNotNull(tableByName[name]) { "Unknown table: $name" }

    /** Only reads. Called inside a transaction, like all private functions here. */
    private suspend fun plan(rows: List<SentRow>, isFile: Boolean, bringBackDeleted: Boolean): Plan {
        val incoming = rows.distinctBy { it.key }.map { it.copy(row = tableOf(it.table).checked(it.row)) }
        val mine = incoming.associate { it.key to tableOf(it.table).findVersion(it.row.id) }
        val new = incoming.filter { mine[it.key] == null }
        val deletedHere = findDeletedHere(new.flatMap { it.profiles + it.key }.toSet())

        fun planned(sent: SentRow): PlannedRow {
            val here = mine[sent.key]
            val merged = if (here == null) {
                MergedRow(sent.row, emptyList())
            } else {
                mergeRows(here, sent.row, MergeRules.of(sent.table))
            }
            return PlannedRow(sent, here, merged)
        }

        val (assets, others) = incoming.partition { it.table == Tables.MEDIA_ASSET }
        val taken = others.filter { sent ->
            mine[sent.key] != null || bringBackDeleted ||
                (sent.key !in deletedHere && sent.profiles.none { it in deletedHere })
        }.map { planned(it) }

        // A photo belongs to no profile. Of a child that was deleted here, nothing uses it any more.
        val takenKeys = taken.map { it.incoming.key }.toSet()
        val usedAssets = taken.mapNotNull { assetIdOf(it.incoming.table, it.merged.row) }.toSet()
        // This phone need not have had the photo: it can have been added on another one after the deletion.
        val refusedAssets = others.filter { it.key !in takenKeys }.mapNotNull { assetIdOf(it.table, it.row) }.toSet()
        val takenAssets = assets.filter { sent ->
            mine[sent.key] != null || sent.row.id in usedAssets || database.mediaAssetDao().isUsed(sent.row.id) ||
                (isFile && sent.key !in deletedHere && sent.row.id !in refusedAssets) ||
                (isFile && bringBackDeleted)
        }.map { planned(it) }

        return Plan(
            rows = taken + takenAssets,
            deletedHere = new.map { it.key }.filter { it.isProfile && it in deletedHere },
        )
    }

    /** The photo that a row shows, if any. */
    private fun assetIdOf(table: String, row: RowVersion): String? = when (table) {
        Tables.MEDIA_LINK -> row.text("assetId")
        Tables.CHILD -> row.text("photoAssetId")
        else -> null
    }

    /** Those of the [keys] that had a row here until it was deleted for good: only its changes are left. */
    private suspend fun findDeletedHere(keys: Set<RowKey>): Set<RowKey> =
        keys.map { it.id }.distinct().chunked(MAX_SQL_VALUES)
            .flatMap { changeLog.findLast(it) }
            .map { RowKey(it.tableName, it.rowId) }
            .filter { it in keys && tableByName[it.table]?.findVersion(it.id) == null }
            .toSet()

    private suspend fun store(plan: Plan) {
        for (planned in plan.rows) {
            val mine = planned.mine
            val merged = planned.merged.row
            if (merged == mine) continue
            val key = planned.incoming.key
            if (mine == null) tableOf(key.table).insertVersion(merged) else tableOf(key.table).updateVersion(merged)
            for (change in newChanges(mine, planned.incoming.row)) {
                changeLog.insert(
                    ChangeLogEntity(
                        tableName = key.table,
                        rowId = key.id,
                        originDevice = change.deviceId,
                        hlc = change,
                    ),
                )
            }
            planned.merged.conflicts.forEach { insert(key, it) }
        }
        // Once and not for each row, because it can write to the disk.
        plan.rows.maxOfOrNull { it.incoming.row.updatedAt }?.let { clock.observe(it) }
    }

    /**
     * The last change of each phone that was not here yet. There can be several: if two other phones changed the
     * row, each of them may still need what the other one did.
     */
    private fun newChanges(mine: RowVersion?, incoming: RowVersion): List<Hlc> =
        incoming.lastChanges().filter { mine == null || !mine.hasChange(it) }.sorted()

    private suspend fun insert(key: RowKey, conflict: FieldConflict) {
        conflicts.insert(
            SyncConflictEntity(
                tableName = key.table,
                rowId = key.id,
                field = conflict.field,
                keptValue = conflict.kept.toString(),
                otherValue = conflict.other.toString(),
                otherDevice = conflict.otherHlc.deviceId,
                otherHlc = conflict.otherHlc,
            ),
        )
    }

    /**
     * Another phone deleted a row for good. Only a child or a pregnancy that is still here matters: its other
     * rows go with it once the user agrees, or stay with it.
     */
    private suspend fun noteDeletion(erased: ErasedRow) {
        val key = RowKey(erased.table, erased.id)
        if (!key.isProfile || tableOf(key.table).findVersion(key.id) == null) return
        // A deletion that was made or agreed to here, before an import brought the profile back.
        if (changeLog.contains(key.table, key.id, erased.hlc)) return
        val isKnown = conflicts.findErasures().any {
            it.tableName == key.table && it.rowId == key.id && it.otherHlc == erased.hlc
        }
        if (isKnown) return
        conflicts.insert(
            SyncConflictEntity(
                tableName = key.table,
                rowId = key.id,
                field = SyncConflictEntity.ERASED,
                keptValue = "false",
                otherValue = "true",
                otherDevice = erased.hlc.deviceId,
                otherHlc = erased.hlc,
            ),
        )
    }

    /**
     * The rows of another phone, with the household of this one. They are the same household; but a phone that
     * joined one keeps the ID of its own in rows made before, until they are merged here (see
     * `PeerRepository.joinHousehold`, which moves them on that phone).
     */
    private suspend fun inThisHousehold(rows: List<SentRow>): List<SentRow> {
        val household = database.householdDao().findCurrent()?.id ?: return rows
        return rows.map { sent ->
            if (sent.table == Tables.HOUSEHOLD || sent.row.householdId == household) {
                sent
            } else {
                sent.copy(row = sent.row.copy(householdId = household))
            }
        }
    }

    /**
     * A pregnancy that ended in a birth counts as many babies as were born of it. Two phones that entered the
     * birth of twins differently (one both, the other only one, before they synced) have each counted their own.
     */
    private suspend fun countBornBabies(pregnancyId: String) {
        val pregnancy = database.pregnancyDao().findById(pregnancyId) ?: return
        if (pregnancy.sync.deletedAt != null || pregnancy.status != PregnancyStatus.BORN) return
        val born = database.erasureDao().childrenOf(pregnancyId).count { child ->
            val number = child.babyIndex
            child.sync.deletedAt == null && child.birthDate != null && number != null &&
                child.id == FixedIds.expectedBaby(pregnancyId, number)
        }
        if (born > pregnancy.babyCount) writer.update(tables.pregnancies, pregnancyId) { it.copy(babyCount = born) }
    }

    private suspend fun fromFile(rows: List<TableRow>): List<SentRow> {
        val household = database.householdDao().findCurrent()
        val rowByKey = rows.associate { it.key to it.row }
        val childrenByPregnancy = rows.filter { it.table == Tables.CHILD }.groupBy { it.row.text("pregnancyId") }
        val owners = RowOwners(
            find = { key -> rowByKey[key] ?: tableByName[key.table]?.findVersion(key.id) },
            childrenOf = { id ->
                childrenByPregnancy[id].orEmpty().map { it.row } +
                    database.erasureDao().childrenOf(id).map { tables.children.versionOf(it) }
            },
        )
        return rows
            .filter { it.table != Tables.DEVICE }
            .filter { it.table != Tables.HOUSEHOLD || household == null || it.row.id == household.id }
            .map { (table, row) ->
                SentRow(table, row.copy(householdId = household?.id ?: row.householdId), owners.of(table, row))
            }
    }

    /**
     * Both parents attached the same file to the same record: the link that was made first stays, with a caption
     * of either. A file that was attached twice on one phone is left alone.
     */
    private suspend fun joinDuplicateLinks() {
        val groups = database.mediaLinkDao().findDuplicates()
            .groupBy { listOf(it.ownerTable, it.ownerId, it.assetId, it.role.name) }
        for (links in groups.values) {
            val first = links.first()
            links.drop(1).filter { it.sync.createdAt.deviceId != first.sync.createdAt.deviceId }
                .fold(first.caption) { caption, link -> join(first.id, caption, link) }
        }
    }

    /** Removes [link] in favour of the one with the ID [keptId] and the caption [kept]. Returns its caption then. */
    private suspend fun join(keptId: String, kept: String?, link: MediaLinkEntity): String? {
        val other = link.caption?.ifBlank { null }
        writer.remove(tables.mediaLinks, link.id)
        if (other == null || other == kept) return kept
        if (kept.isNullOrBlank()) {
            writer.update(tables.mediaLinks, keptId) { it.copy(caption = other) }
            return other
        }
        insert(
            RowKey(Tables.MEDIA_LINK, keptId),
            FieldConflict(
                field = "caption",
                kept = JsonPrimitive(kept),
                other = JsonPrimitive(other),
                otherHlc = link.sync.fieldClocks["caption"] ?: link.sync.updatedAt,
            ),
        )
        return kept
    }

    companion object {
        /** SQLite takes 999 in one query on older phones. */
        private const val MAX_SQL_VALUES = 500

        /**
         * All rows of another database, also the removed ones, for [preview] and [importRows]. For the database of
         * an export, opened with the app's migrations.
         */
        suspend fun rowsOf(source: AppDatabase): List<TableRow> = withContext(Dispatchers.IO) {
            SyncedTables(source).all.flatMap { table ->
                val ids = source.query("SELECT id FROM `${table.name}` ORDER BY rowid", null).use { rows ->
                    buildList { while (rows.moveToNext()) add(rows.getString(0)) }
                }
                ids.mapNotNull { id -> table.findVersion(id)?.let { TableRow(table.name, it) } }
            }
        }
    }
}
