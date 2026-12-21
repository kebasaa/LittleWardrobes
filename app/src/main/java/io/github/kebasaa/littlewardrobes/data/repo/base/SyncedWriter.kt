package io.github.kebasaa.littlewardrobes.data.repo.base

import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.SyncedDao
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import io.github.kebasaa.littlewardrobes.domain.merge.changedAt
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * A synced table, as [SyncedWriter] sees it.
 *
 * @param name the table name in the database, also used in `ChangeLog` and sync messages.
 * @param serializer of the entity, e.g. `ChildEntity.serializer()`.
 */
class SyncedTable<T : SyncedRow<T>>(
    val name: String,
    val dao: SyncedDao<T>,
    val serializer: KSerializer<T>,
) {
    /** The values of [row] by field name, without `id` and [SyncMeta]. */
    fun fieldsOf(row: T): Map<String, JsonElement> =
        json.encodeToJsonElement(serializer, row).jsonObject.filterKeys { it != ID && it != SYNC }

    // For the merge (domain/merge, data/merge), which treats all tables alike.

    fun versionOf(row: T): RowVersion = with(row.sync) {
        RowVersion(row.id, householdId, createdAt, updatedAt, deletedAt, fieldClocks, fieldsOf(row))
    }

    /**
     * Throws [kotlinx.serialization.SerializationException] if [version] does not fit this table, e.g. because
     * it comes from a newer version of the app. Fields that are missing get their default value.
     */
    fun rowOf(version: RowVersion): T {
        val sync = SyncMeta(
            householdId = version.householdId,
            createdAt = version.createdAt,
            updatedAt = version.updatedAt,
            updatedBy = version.updatedAt.deviceId,
            deletedAt = version.deletedAt,
            fieldClocks = version.clocks,
        )
        val id = JsonPrimitive(version.id)
        val fields = version.fields + (ID to id) + (SYNC to json.encodeToJsonElement(SyncMeta.serializer(), sync))
        return json.decodeFromJsonElement(serializer, JsonObject(fields))
    }

    /** [version] as this table would store it. Throws like [rowOf]. */
    fun checked(version: RowVersion): RowVersion = versionOf(rowOf(version))

    /** Also a removed row, like [SyncedDao.findById]. */
    suspend fun findVersion(id: String): RowVersion? = dao.findById(id)?.let { versionOf(it) }

    suspend fun insertVersion(version: RowVersion) = dao.insert(rowOf(version))

    suspend fun updateVersion(version: RowVersion) = dao.update(rowOf(version))

    private companion object {
        const val ID = "id"
        const val SYNC = "sync"

        /** Fields that have their default value count too. */
        val json = Json { encodeDefaults = true }
    }
}

/**
 * The base of all repositories: every change the user makes to a synced row goes through here
 * (work_plan.md B3, B8). Each method writes, in one transaction, the row with its [SyncMeta]
 * and one `ChangeLog` entry. Nothing is deleted from the database: [remove] sets `deletedAt`. The one
 * exception is [erase], for a child that the parents delete for good.
 *
 * ```
 * class ClothingSizeRepository(private val writer: SyncedWriter, dao: ClothingSizeRecordDao) {
 *     private val table = SyncedTable("ClothingSizeRecord", dao, ClothingSizeRecordEntity.serializer())
 *
 *     suspend fun create(childId: String, date: LocalDate, sizeKey: String) =
 *         writer.add(table, ClothingSizeRecordEntity(uuidV7(), childId, date, sizeKey))
 *
 *     suspend fun setSize(id: String, sizeKey: String) =
 *         writer.update(table, id) { it.copy(sizeKey = sizeKey) }
 * }
 * ```
 *
 * Rows received from another device are not written here but by `MergeRepository`, which
 * keeps their original timestamps.
 */
class SyncedWriter(
    private val store: SyncStore,
    private val clock: HlcClock,
) {
    /** Makes several changes in one transaction: all of them are stored or none. */
    suspend fun <R> transaction(block: suspend () -> R): R = store.inTransaction(block)

    /**
     * Adds [row] and returns it as stored. Its `sync` is ignored.
     *
     * A row with a fixed ID (`FixedIds`) may exist already. If it was removed, it is revived with
     * the values of [row]. If it is live, it stays as it is and is returned unchanged.
     *
     * @param householdId only for the household row itself, which is its own household.
     */
    suspend fun <T : SyncedRow<T>> add(
        table: SyncedTable<T>,
        row: T,
        householdId: String? = null,
    ): T = store.inTransaction {
        val existing = table.dao.findById(row.id)
        when {
            existing == null -> insert(table, row, householdId ?: store.householdId())
            existing.sync.deletedAt == null -> existing
            else -> change(
                table,
                old = existing,
                new = row,
                fields = changedFields(table, existing, row) + SyncMeta.DELETED_AT,
                removed = false,
            )
        }
    }

    /**
     * Changes the live row [id] and returns it as stored. [transform] gets the current row inside
     * the transaction, so `it.copy(haveCount = it.haveCount + 1)` is safe. If nothing changed,
     * nothing is written.
     *
     * Returns null, without calling [transform], if there is no such row or it was removed in the
     * meantime, e.g. by a sync.
     */
    suspend fun <T : SyncedRow<T>> update(
        table: SyncedTable<T>,
        id: String,
        transform: (T) -> T,
    ): T? = store.inTransaction {
        val existing = table.dao.findById(id)
        if (existing == null || existing.sync.deletedAt != null) {
            null
        } else {
            val new = transform(existing)
            require(new.id == id) { "The ID of a row cannot change" }
            val fields = changedFields(table, existing, new)
            if (fields.isEmpty()) existing else change(table, existing, new, fields, removed = false)
        }
    }

    /** Removes the row [id] (soft delete). Returns false if there is no such live row. */
    suspend fun <T : SyncedRow<T>> remove(table: SyncedTable<T>, id: String): Boolean =
        store.inTransaction {
            val existing = table.dao.findById(id)
            if (existing == null || existing.sync.deletedAt != null) {
                false
            } else {
                change(table, existing, existing, setOf(SyncMeta.DELETED_AT), removed = true)
                true
            }
        }

    /**
     * Brings the removed row [id] back with the values it had (undo). Returns it as stored, also
     * if it was live already; null if it never existed.
     */
    suspend fun <T : SyncedRow<T>> restore(table: SyncedTable<T>, id: String): T? =
        store.inTransaction {
            val existing = table.dao.findById(id)
            if (existing == null || existing.sync.deletedAt == null) {
                existing
            } else {
                change(table, existing, existing, setOf(SyncMeta.DELETED_AT), removed = false)
            }
        }

    /**
     * Confirms the values that [fields] of the row [id] have, as if the user had entered them again now, and returns
     * the row as stored; null if there is no such row. With [SyncMeta.DELETED_AT], it confirms whether the row is
     * removed. Only for `SyncConflicts`, when the parents keep a value: the decision then reaches the other phones,
     * which stop asking about it.
     */
    suspend fun <T : SyncedRow<T>> confirm(table: SyncedTable<T>, id: String, fields: Set<String>): T? =
        store.inTransaction {
            val existing = table.dao.findById(id)
            if (existing == null || fields.isEmpty()) {
                existing
            } else {
                change(table, existing, existing, fields, removed = existing.sync.deletedAt != null)
            }
        }

    /**
     * Deletes the row [id] from the database for good, whether it was removed before or not. Returns false if
     * there is no such row. Only for `ErasureRepository`; everything else is removed with [remove].
     *
     * The `ChangeLog` entry stays and tells the sync about it: an entry whose row is not there any more is
     * one of a row that was erased.
     */
    suspend fun <T : SyncedRow<T>> erase(table: SyncedTable<T>, id: String): Boolean =
        store.inTransaction {
            val existing = table.dao.findById(id)
            if (existing == null) {
                false
            } else {
                clock.observe(existing.sync.updatedAt)
                val now = clock.next()
                table.dao.delete(existing)
                store.appendChange(RowChange(table.name, id, now.deviceId, now))
                true
            }
        }

    private suspend fun <T : SyncedRow<T>> insert(table: SyncedTable<T>, row: T, householdId: String): T {
        val now = clock.next()
        // DELETED_AT too: adding the row is also a decision that it is not removed, which counts
        // if another device added and removed a row with the same fixed ID.
        val fields = table.fieldsOf(row).keys + SyncMeta.DELETED_AT
        val stored = row.withSync(
            SyncMeta(
                householdId = householdId,
                createdAt = now,
                updatedAt = now,
                updatedBy = now.deviceId,
                deletedAt = null,
                fieldClocks = fields.associateWith { now },
            ),
        )
        table.dao.insert(stored)
        store.appendChange(RowChange(table.name, stored.id, now.deviceId, now))
        return stored
    }

    private suspend fun <T : SyncedRow<T>> change(
        table: SyncedTable<T>,
        old: T,
        new: T,
        fields: Set<String>,
        removed: Boolean,
    ): T {
        // The row may come from a phone whose clock is ahead, or from before a restore.
        clock.observe(old.sync.updatedAt)
        val now = clock.next()
        val stored = new.withSync(
            old.sync.copy(
                updatedAt = now,
                updatedBy = now.deviceId,
                deletedAt = if (removed) now else null,
                fieldClocks = old.sync.fieldClocks.changedAt(now, fields),
            ),
        )
        table.dao.update(stored)
        store.appendChange(RowChange(table.name, stored.id, now.deviceId, now))
        return stored
    }

    private fun <T : SyncedRow<T>> changedFields(table: SyncedTable<T>, old: T, new: T): Set<String> {
        val before = table.fieldsOf(old)
        return table.fieldsOf(new).filter { (field, value) -> before[field] != value }.keys
    }
}
