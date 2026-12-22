package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A value that two phones changed at the same time, for the parents to review (SYNC-11), with the row as it is now.
 *
 * @property kept the value that is in the row now; [other] the one that lost. For a [MergeRules] group, an object
 *   with its fields; for [SyncMeta.DELETED_AT], the time of the removal or null.
 */
data class OpenConflict(
    val id: Long,
    val table: String,
    val field: String,
    val row: RowVersion,
    val kept: JsonElement,
    val other: JsonElement,
)

/**
 * The conflicts of the merge that the parents review (`SyncConflict`, work_plan.md B8 "Merge"): keep what is there,
 * or take the other value. Changes go through [SyncedWriter], so the other phones get the choice with the next sync.
 *
 * Left out, since they say nothing to parents or are settled already:
 * - the order of lists (`sortOrder`), a file's own data (`MediaAsset`, `originalFileName`) and the technical fields
 *   of a phone's entry;
 * - what a row is and belongs to, which no screen changes after it was created ([fixedFields]): its child, its
 *   item or entry, the built-in key, where a size came from, and every field of a copy or move of clothes, which
 *   is history (SYNC-14);
 * - the number of babies and the end of a pregnancy that ended in a birth: they follow the births;
 * - a conflict whose row is no longer there, or whose value has been changed since: someone has decided already.
 *
 * The questions about profiles deleted on another phone are not here: `DeletionQuestionRepository`.
 */
class SyncConflicts(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val now: () -> Instant = { Instant.ofEpochMilli(System.currentTimeMillis()) },
) {
    private val dao = database.syncConflictDao()
    private val tableByName = tables.all.associateBy { it.name }

    /** Those to review, oldest first. Looked at again after every change: it may have settled one. */
    val open: Flow<List<OpenConflict>> =
        combine(dao.observeOpen(), database.changeLogDao().observeLastSeq()) { list, _ -> list }
            .conflate()
            .map { list -> list.mapNotNull { toReview(it) } }
            .distinctUntilChanged()

    /**
     * Keeps the value that is there, as a decision that reaches the other phones: one that has the same question,
     * e.g. from an import, does not ask it any more (`MergeRepository`).
     */
    suspend fun keep(id: Long) {
        writer.transaction {
            val conflict = dao.findById(id)?.takeIf { it.resolvedAt == null } ?: return@transaction
            toReview(conflict)?.let { open ->
                val fields = if (isGroup(open.table, open.field)) fieldsOf(conflict) else setOf(open.field)
                onTable(open.table, Confirm(open.row.id, fields))
            }
            dao.resolve(id, now())
        }
    }

    /** Takes the value of the other phone, if the conflict is still open. One that is settled already is closed. */
    suspend fun takeOther(id: Long) {
        writer.transaction {
            val conflict = dao.findById(id)?.takeIf { it.resolvedAt == null } ?: return@transaction
            val open = toReview(conflict)
            if (open == null) {
                dao.resolve(id, now())
                return@transaction
            }
            if (open.field == SyncMeta.DELETED_AT) {
                val action = if (open.other is JsonNull) Restore(open.row.id) else Remove(open.row.id)
                onTable(open.table, action)
            } else {
                val values = if (isGroup(open.table, open.field)) {
                    (open.other as? JsonObject).orEmpty()
                } else {
                    mapOf(open.field to open.other)
                }
                onTable(open.table, SetFields(open.row.id, values))
            }
            dao.resolve(id, now())
        }
    }

    private suspend fun toReview(conflict: SyncConflictEntity): OpenConflict? {
        if (conflict.field == SyncConflictEntity.ERASED || isLeftOut(conflict.tableName, conflict.field)) return null
        val row = tableByName[conflict.tableName]?.findVersion(conflict.rowId) ?: return null
        val kept = parse(conflict.keptValue) ?: return null
        val other = parse(conflict.otherValue) ?: return null
        val current = when {
            conflict.field == SyncMeta.DELETED_AT -> row.deletedAt?.let { JsonPrimitive(it.toString()) } ?: JsonNull
            row.deletedAt != null -> return null
            isGroup(conflict.tableName, conflict.field) ->
                fieldsOf(conflict).let { group -> JsonObject(row.fields.filterKeys { it in group }) }
            else -> row.fields[conflict.field] ?: JsonNull
        }
        // A removal is compared by whether there is one: the row may have been removed again since.
        val isSettled = if (conflict.field == SyncMeta.DELETED_AT) {
            (current is JsonNull) != (kept is JsonNull)
        } else {
            current != kept
        }
        if (isSettled || isFollowingBirths(conflict, row)) return null
        return OpenConflict(conflict.id, conflict.tableName, conflict.field, row, kept, other)
    }

    private fun fieldsOf(conflict: SyncConflictEntity): Set<String> =
        MergeRules.of(conflict.tableName).groups.firstOrNull { it.name == conflict.field }?.fields.orEmpty().toSet()

    private fun isGroup(table: String, field: String): Boolean = MergeRules.of(table).groups.any { it.name == field }

    private fun isFollowingBirths(conflict: SyncConflictEntity, row: RowVersion): Boolean =
        conflict.tableName == Tables.PREGNANCY && conflict.field in setOf("babyCount", "endDate") &&
            (row.fields["status"] as? JsonPrimitive)?.content == PregnancyStatus.BORN.name

    private fun parse(json: String): JsonElement? = try {
        Json.parseToJsonElement(json)
    } catch (e: SerializationException) {
        null
    }

    /** Something to do with a row of a table, whatever its type. */
    private interface TableAction {
        suspend fun <T : SyncedRow<T>> on(table: SyncedTable<T>)
    }

    private inner class SetFields(private val id: String, private val values: Map<String, JsonElement>) : TableAction {
        override suspend fun <T : SyncedRow<T>> on(table: SyncedTable<T>) {
            writer.update(table, id) { row ->
                val version = table.versionOf(row)
                table.rowOf(version.copy(fields = version.fields + values))
            }
        }
    }

    private inner class Confirm(private val id: String, private val fields: Set<String>) : TableAction {
        override suspend fun <T : SyncedRow<T>> on(table: SyncedTable<T>) {
            writer.confirm(table, id, fields)
        }
    }

    private inner class Remove(private val id: String) : TableAction {
        override suspend fun <T : SyncedRow<T>> on(table: SyncedTable<T>) {
            writer.remove(table, id)
        }
    }

    private inner class Restore(private val id: String) : TableAction {
        override suspend fun <T : SyncedRow<T>> on(table: SyncedTable<T>) {
            writer.restore(table, id)
        }
    }

    private suspend fun onTable(name: String, action: TableAction) {
        when (name) {
            Tables.HOUSEHOLD -> action.on(tables.households)
            Tables.DEVICE -> action.on(tables.devices)
            Tables.CHILD -> action.on(tables.children)
            Tables.PREGNANCY -> action.on(tables.pregnancies)
            Tables.PREGNANCY_ENTRY -> action.on(tables.pregnancyEntries)
            Tables.PREGNANCY_BABY_VALUES -> action.on(tables.pregnancyBabyValues)
            Tables.INVENTORY_CATEGORY -> action.on(tables.inventoryCategories)
            Tables.INVENTORY_ITEM -> action.on(tables.inventoryItems)
            Tables.INVENTORY_LINE -> action.on(tables.inventoryLines)
            Tables.INVENTORY_TRANSFER -> action.on(tables.inventoryTransfers)
            Tables.MEASUREMENT -> action.on(tables.measurements)
            Tables.CLOTHING_SIZE_RECORD -> action.on(tables.clothingSizeRecords)
            Tables.SIZE_OVERRIDE -> action.on(tables.sizeOverrides)
            Tables.SHOE_SIZE_RECORD -> action.on(tables.shoeSizeRecords)
            Tables.MILESTONE_DEFINITION -> action.on(tables.milestoneDefinitions)
            Tables.MILESTONE_RECORD -> action.on(tables.milestoneRecords)
            Tables.TIMELINE_EVENT -> action.on(tables.timelineEvents)
            Tables.MEDIA_ASSET -> action.on(tables.mediaAssets)
            Tables.MEDIA_LINK -> action.on(tables.mediaLinks)
        }
    }

    companion object {
        /** Fields whose conflicts are not shown, in any table. `childId`: a row never moves to another child. */
        private val leftOutFields = setOf("sortOrder", "originalFileName", "childId")

        /** Of a phone's entry, only its name is something to choose. */
        private val deviceFields = setOf("name")

        /** What a row is: set when it is created and never changed by a screen. */
        private val fixedFields = mapOf(
            Tables.CLOTHING_SIZE_RECORD to setOf("source"),
            Tables.INVENTORY_CATEGORY to setOf("kind", "builtInKey"),
            Tables.INVENTORY_ITEM to setOf("builtInKey"),
            Tables.INVENTORY_LINE to setOf("itemId"),
            Tables.MEDIA_LINK to setOf("assetId", "ownerTable", "ownerId", "role"),
            Tables.PREGNANCY_ENTRY to setOf("pregnancyId"),
            Tables.PREGNANCY_BABY_VALUES to setOf("entryId", "babyIndex"),
            Tables.MILESTONE_RECORD to setOf("definitionKey"),
            Tables.TIMELINE_EVENT to setOf("type", "measurementId"),
        )

        fun isLeftOut(table: String, field: String): Boolean = field in leftOutFields ||
            table == Tables.MEDIA_ASSET ||
            (table == Tables.DEVICE && field !in deviceFields) ||
            // History: only whether it is there can differ.
            (table == Tables.INVENTORY_TRANSFER && field != SyncMeta.DELETED_AT) ||
            field in fixedFields[table].orEmpty()
    }
}
