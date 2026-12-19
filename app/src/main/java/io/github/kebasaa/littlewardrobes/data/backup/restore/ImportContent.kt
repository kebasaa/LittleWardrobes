package io.github.kebasaa.littlewardrobes.data.backup.restore

import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteFullException
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportManifest
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportTables
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChangeLogEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.data.merge.RowKey
import io.github.kebasaa.littlewardrobes.data.merge.TableRow
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * What the database of an export holds.
 *
 * @property rows of all synced tables, also the removed ones.
 * @property assets the photos and videos among the [rows], without the removed ones.
 * @property erased the changes of rows that were deleted for good on the phone of the export.
 */
internal class ImportContent(
    val rows: List<TableRow>,
    val assets: List<MediaAssetEntity>,
    val erased: List<ChangeLogEntity>,
    val conflicts: List<SyncConflictEntity>,
    val photoReminders: List<PhotoReminderEntity>,
)

/**
 * Reads the database of an export, also one of an older version of the app: Room runs the migrations on [file],
 * which is a temporary copy. Throws [ImportException] if anything in it does not fit.
 */
internal suspend fun readDatabase(context: Context, file: File, manifest: ExportManifest): ImportContent = try {
    checkStructure(file, manifest)
    val database = AppDatabase.create(context, file.path)
    try {
        read(database, manifest)
    } finally {
        database.close()
    }
} catch (e: CancellationException) {
    throw e
} catch (e: SQLiteFullException) {
    throw ImportException(ImportProblem.NO_SPACE, e)
} catch (e: RuntimeException) {
    // SQLite, Room, and the converters of the columns each have their own.
    throw damaged(e)
}

/**
 * Before Room sees the file. If that is damaged, Android deletes it and Room makes an empty one, which would look
 * like an export without any content.
 */
private fun checkStructure(file: File, manifest: ExportManifest) {
    val ignoringDamage = DatabaseErrorHandler { }
    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, ignoringDamage).use { db ->
        val result = DatabaseUtils.stringForQuery(db, "PRAGMA quick_check(1)", null)
        if (result != "ok" || db.version != manifest.schemaVersion) throw damaged()

        // The app makes only tables and indexes. Anything else could run when Room changes something.
        val others = DatabaseUtils.longForQuery(
            db,
            "SELECT COUNT(*) FROM sqlite_master WHERE type NOT IN ('table', 'index') OR sql LIKE 'CREATE VIRTUAL%'",
            null,
        )
        if (others != 0L) throw damaged()

        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getString(0)) }
        }.filterNot { ExportTables.isInternal(it) }
        val expected = manifest.tables.associate { it.name to it.rows.toLong() }
        // Those that were left out are there too, empty.
        val found = tables.associateWith { DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM `$it`", null) }
        if (!found.keys.containsAll(expected.keys) || found.any { (table, rows) -> rows != (expected[table] ?: 0L) }) {
            throw damaged()
        }
    }
}

private suspend fun read(database: AppDatabase, manifest: ExportManifest): ImportContent {
    val tables = SyncedTables(database)
    val names = tables.all.map { it.name }.toSet()
    val rows = MergeRepository.rowsOf(database)
    if (rows.isEmpty() && manifest.tables.any { it.name in names && it.rows > 0 }) throw damaged()
    val assets = rows.filter { it.table == Tables.MEDIA_ASSET }.map { tables.mediaAssets.rowOf(it.row) }
    val content = ImportContent(
        rows = rows,
        assets = assets.filter { it.sync.deletedAt == null },
        erased = findErased(database, rows.map { it.key }.toSet()),
        conflicts = database.syncConflictDao().findAll(),
        photoReminders = database.photoReminderDao().findAll(),
    )

    // A photo is found by its hash, and its ID comes from that too.
    if (assets.any { !it.sha256.matches(Sha256) || it.id != FixedIds.mediaAsset(it.sha256) }) throw damaged()
    if (content.erased.any { it.tableName !in names } || content.conflicts.any { it.tableName !in names }) {
        throw damaged()
    }
    content.conflicts.forEach { conflict ->
        Json.parseToJsonElement(conflict.keptValue)
        Json.parseToJsonElement(conflict.otherValue)
    }
    val clocks = rows.asSequence().flatMap { (_, row) ->
        row.clocks.values.asSequence() + listOfNotNull(row.createdAt, row.updatedAt, row.deletedAt)
    } + content.erased.map { it.hlc } + content.conflicts.map { it.otherHlc }
    if (clocks.any { !it.isPlausible() }) throw damaged()
    return content
}

private suspend fun findErased(database: AppDatabase, rows: Set<RowKey>): List<ChangeLogEntity> {
    val erased = mutableListOf<ChangeLogEntity>()
    var after = 0L
    while (true) {
        val page = database.changeLogDao().findAfterSeq(after, PAGE_ROWS)
        if (page.isEmpty()) return erased
        erased += page.filter { RowKey(it.tableName, it.rowId) !in rows }
        after = page.last().seq
    }
}

/**
 * This phone's clock never goes back behind a timestamp that it has seen. One from the far future would stay with
 * the family for good, and at the very end of what fits into a timestamp no change would be possible any more.
 *
 * A clock that was set a few years ahead by mistake is no reason to refuse a backup.
 */
private fun Hlc.isPlausible(): Boolean = wallMillis < LatestTime

private val LatestTime: Long = Instant.parse("2100-01-01T00:00:00Z").toEpochMilli()

internal val Sha256 = Regex("[0-9a-f]{64}")

private const val PAGE_ROWS = 1_000
