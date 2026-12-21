package io.github.kebasaa.littlewardrobes.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val FILE = "migration.db"

/**
 * Takes [column] (as `CREATE TABLE` has it, e.g. "`neutralCount` INTEGER") out of [table], keeping its rows and
 * indexes. Nothing happens if the table is not there; a table without the column fails the test.
 */
private fun SQLiteDatabase.dropColumn(table: String, column: String) {
    fun statements(type: String): List<String> = rawQuery(
        "SELECT sql FROM sqlite_master WHERE type = ? AND tbl_name = ? AND sql IS NOT NULL",
        arrayOf(type, table),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    val newTable = statements("table").singleOrNull() ?: return
    val indexes = statements("index")
    val oldTable = newTable.replace("$column, ", "")
    assertTrue("No column to leave out: $newTable", oldTable != newTable)

    execSQL("ALTER TABLE `$table` RENAME TO `Newer`")
    execSQL(oldTable)
    val columns = rawQuery("SELECT * FROM `$table`", null)
        .use { it.columnNames.joinToString { name -> "`$name`" } }
    execSQL("INSERT INTO `$table` ($columns) SELECT $columns FROM `Newer`")
    execSQL("DROP TABLE `Newer`")
    indexes.forEach { execSQL(it) }
}

/** Turns a database file into one of version 2, which had no `SyncPeer.lastSeq`. All other tables are the same. */
internal fun goBackToVersion2(path: String) {
    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.dropColumn("SyncPeer", "`lastSeq` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE room_master_table SET identity_hash = 'version 2'")
        db.version = 2
    }
}

/** Turns a database file into one of version 1, which had no `neutralCount` either. */
internal fun goBackToVersion1(path: String) {
    goBackToVersion2(path)
    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.dropColumn("InventoryLine", "`neutralCount` INTEGER")
        db.execSQL("UPDATE room_master_table SET identity_hash = 'version 1'")
        db.version = 1
    }
}

/**
 * What is on a phone is still there after an update. Room itself checks in each test that the tables are then as
 * the entities describe them.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val line =
        InventoryLineEntity("line", "child", "item", "eu68", Season.SUMMER, 4, 6, note = "note", isNeutral = true)

    /** Opens the database as the app does, with its migrations. */
    private fun <T> withDatabase(block: suspend (AppDatabase) -> T): T {
        val database = AppDatabase.create(context, FILE)
        try {
            return runBlocking { block(database) }
        } finally {
            database.close()
        }
    }

    @Test
    fun version2AddsTheNumberOfNeutralPieces() {
        withDatabase { it.inventoryLineDao().insert(line) }
        goBackToVersion1(context.getDatabasePath(FILE).path)

        withDatabase { database ->
            val dao = database.inventoryLineDao()
            // Marked before, so all pieces are neutral.
            assertEquals(line, dao.findById("line"))
            dao.update(line.copy(neutralCount = 2))
        }
        withDatabase { assertEquals(2, it.inventoryLineDao().findById("line")?.neutralCount) }
    }

    @Test
    fun version3StartsReadingEachPhoneFromTheStart() {
        val known = SyncPeerEntity("peer", lastSeenAddress = "192.168.1.7:47632", lastSyncAt = Instant.EPOCH)
        withDatabase { it.syncPeerDao().save(known) }
        goBackToVersion2(context.getDatabasePath(FILE).path)

        withDatabase { database ->
            val dao = database.syncPeerDao()
            assertEquals(known.copy(lastSeq = 0), dao.findById("peer"))
            dao.save(known.copy(lastSeq = 42))
        }
        withDatabase { assertEquals(42L, it.syncPeerDao().findById("peer")?.lastSeq) }
    }
}
