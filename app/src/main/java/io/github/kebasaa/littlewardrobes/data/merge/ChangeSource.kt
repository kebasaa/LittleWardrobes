package io.github.kebasaa.littlewardrobes.data.merge

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables

/**
 * What this phone has to send to another one (work_plan.md B8 "Protocol"), read along its `ChangeLog`: each
 * changed row as it is now, or that it was deleted for good.
 *
 * The other phone remembers how far it has read (`ChangeBatch.lastSeq`). Reading again from an earlier place
 * does no harm.
 */
class ChangeSource(private val database: AppDatabase, private val tables: SyncedTables) {
    private val tableByName = tables.all.associateBy { it.name }
    private val changeLog = database.changeLogDao()

    /**
     * @param after the [ChangeBatch.lastSeq] of the last part that was applied, 0 to start.
     * @param forDevice the ID of the phone that gets the changes. Its own ones are left out.
     * @param limit of the entries of the log, at most a few hundred.
     */
    suspend fun read(after: Long, forDevice: String, limit: Int = 200): ChangeBatch = database.withTransaction {
        val entries = changeLog.findAfterSeq(after, limit)
        val keys = entries.filter { it.originDevice != forDevice }.map { RowKey(it.tableName, it.rowId) }.distinct()
        val owners = RowOwners(
            find = { key -> tableByName[key.table]?.findVersion(key.id) },
            childrenOf = { id ->
                database.erasureDao().childrenOf(id).map { tables.children.versionOf(it) }
            },
        )

        val rows = linkedMapOf<RowKey, SentRow>()
        suspend fun add(key: RowKey): Boolean {
            if (key in rows) return true
            val row = tableByName[key.table]?.findVersion(key.id) ?: return false
            rows[key] = SentRow(key.table, row, owners.of(key.table, row))
            return true
        }
        val erased = keys.filterNot { add(it) }
        // A photo always comes with what shows it. A phone that deleted the last record with it has not kept it.
        for (sent in rows.values.toList()) {
            val assetId = when (sent.table) {
                Tables.MEDIA_LINK -> sent.row.text("assetId")
                Tables.CHILD -> sent.row.text("photoAssetId")
                else -> null
            }
            if (assetId != null) add(RowKey(Tables.MEDIA_ASSET, assetId))
        }

        // The last entry of a row says which deletion it was, see DeletionQuestionRepository.delete.
        val deletions = if (erased.isEmpty()) emptyList() else changeLog.findLast(erased.map { it.id }.distinct())
        ChangeBatch(
            rows = rows.values.toList(),
            erased = deletions.filter { RowKey(it.tableName, it.rowId) in erased }
                .map { ErasedRow(it.tableName, it.rowId, it.hlc) },
            lastSeq = entries.lastOrNull()?.seq ?: after,
            isLast = entries.size < limit,
        )
    }
}
