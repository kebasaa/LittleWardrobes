package io.github.kebasaa.littlewardrobes.data.backup.export

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The rows of an export in a new SQLite [file] of the same structure, which the JSON and CSV files are then
 * written from. Room can open it like the app's own database, also after an update of the app: it has the
 * version, so the migrations apply.
 *
 * The rows are copied one by one into an empty file. `VACUUM INTO` would need SQLite 3.27, but Android has that
 * only since version 11, and a copy of the file with rows deleted afterwards could still hold them in its free
 * pages. Here nothing but the chosen rows was ever in the file.
 */
internal class DatabaseCopy private constructor(
    val file: File,
    val db: SQLiteDatabase,
    val version: Int,
    val tables: List<ExportedTable>,
    val leftOut: List<LeftOutTable>,
) : Closeable {

    override fun close() = db.close()

    private class Content(val version: Int, val tables: List<ExportedTable>, val leftOut: List<LeftOutTable>)

    companion object {
        /**
         * Everything is read in one transaction, which others wait for before they change anything. So the copy
         * shows one moment, however long writing the photos takes afterwards.
         */
        suspend fun create(source: AppDatabase, scope: ExportScope, file: File): DatabaseCopy {
            val target = SQLiteDatabase.openOrCreateDatabase(file, null)
            try {
                // Everything in the one file, without a -wal beside it.
                target.disableWriteAheadLogging()
                val content = source.withTransaction { copy(source.openHelper.writableDatabase, target, scope) }
                return DatabaseCopy(file, target, content.version, content.tables, content.leftOut)
            } catch (e: Throwable) {
                target.close()
                throw e
            }
        }

        private suspend fun copy(source: SupportSQLiteDatabase, target: SQLiteDatabase, scope: ExportScope): Content {
            val isHousehold = scope.kind == ExportScope.Kind.HOUSEHOLD
            val conditions = if (isHousehold) emptyMap() else ExportTables.conditions(scope)
            val tables = mutableListOf<ExportedTable>()
            val leftOut = mutableListOf<LeftOutTable>()

            target.beginTransaction()
            try {
                val (tableParts, otherParts) = partsOf(source).partition { it.type == "table" }
                // The tables that are left out are there too, empty, because the app expects all of them.
                tableParts.forEach { target.execSQL(it.sql) }
                for (table in tableParts.map { it.name }) {
                    val condition = when {
                        ExportTables.isInternal(table) -> "1"
                        table in ExportTables.never -> null
                        isHousehold -> "1"
                        else -> conditions[table]
                    }
                    if (condition == null) {
                        leftOut += LeftOutTable(table, ExportTables.reasonToLeaveOut(table))
                    } else {
                        val rows = copyRows(source, target, table, condition)
                        if (!ExportTables.isInternal(table)) tables += ExportedTable(table, rows)
                    }
                }
                otherParts.forEach { target.execSQL(it.sql) }
                target.version = source.version
                target.setTransactionSuccessful()
            } finally {
                target.endTransaction()
            }
            return Content(source.version, tables, leftOut)
        }

        private class Part(val type: String, val name: String, val sql: String)

        /** The tables and indexes. SQLite and Android make their own ones themselves. */
        private fun partsOf(source: SupportSQLiteDatabase): List<Part> =
            source.query("SELECT type, name, sql FROM sqlite_master WHERE sql IS NOT NULL ORDER BY name").use { rows ->
                buildList {
                    while (rows.moveToNext()) add(Part(rows.getString(0), rows.getString(1), rows.getString(2)))
                }
            }.filterNot { it.name == ExportTables.ANDROID_METADATA || it.name.startsWith("sqlite_") }

        private suspend fun copyRows(
            source: SupportSQLiteDatabase,
            target: SQLiteDatabase,
            table: String,
            condition: String,
        ): Int = source.query("SELECT * FROM `$table` WHERE $condition ORDER BY rowid").use { rows ->
            val columns = rows.columnNames.joinToString { "`$it`" }
            val values = rows.columnNames.joinToString { "?" }
            target.compileStatement("INSERT INTO `$table` ($columns) VALUES ($values)").use { insert ->
                var count = 0
                while (rows.moveToNext()) {
                    if (count % ROWS_BETWEEN_CHECKS == 0) currentCoroutineContext().ensureActive()
                    for (column in 0 until rows.columnCount) insert.bind(column, rows)
                    insert.executeInsert()
                    count++
                }
                count
            }
        }

        private fun SQLiteStatement.bind(column: Int, row: Cursor) {
            val parameter = column + 1
            when (row.getType(column)) {
                Cursor.FIELD_TYPE_NULL -> bindNull(parameter)
                Cursor.FIELD_TYPE_INTEGER -> bindLong(parameter, row.getLong(column))
                Cursor.FIELD_TYPE_FLOAT -> bindDouble(parameter, row.getDouble(column))
                Cursor.FIELD_TYPE_BLOB -> bindBlob(parameter, row.getBlob(column))
                else -> bindString(parameter, row.getString(column))
            }
        }

        private const val ROWS_BETWEEN_CHECKS = 200
    }
}
