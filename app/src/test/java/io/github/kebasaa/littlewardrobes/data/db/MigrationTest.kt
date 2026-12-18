package io.github.kebasaa.littlewardrobes.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val FILE = "migration.db"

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

    /** Turns the file into one of version 1, which had no `neutralCount`. All other tables are the same. */
    private fun goBackToVersion1() {
        val path = context.getDatabasePath(FILE).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            fun statements(type: String): List<String> = db.rawQuery(
                "SELECT sql FROM sqlite_master WHERE type = ? AND tbl_name = 'InventoryLine' AND sql IS NOT NULL",
                arrayOf(type),
            ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

            val newTable = statements("table").single()
            val indexes = statements("index")
            val oldTable = newTable.replace("`neutralCount` INTEGER, ", "")
            assertTrue("No column to leave out: $newTable", oldTable != newTable)

            db.execSQL("ALTER TABLE `InventoryLine` RENAME TO `Newer`")
            db.execSQL(oldTable)
            val columns = db.rawQuery("SELECT * FROM `InventoryLine`", null)
                .use { it.columnNames.joinToString { name -> "`$name`" } }
            db.execSQL("INSERT INTO `InventoryLine` ($columns) SELECT $columns FROM `Newer`")
            db.execSQL("DROP TABLE `Newer`")
            indexes.forEach { db.execSQL(it) }
            db.execSQL("UPDATE room_master_table SET identity_hash = 'version 1'")
            db.version = 1
        }
    }

    @Test
    fun version2AddsTheNumberOfNeutralPieces() {
        withDatabase { it.inventoryLineDao().insert(line) }
        goBackToVersion1()

        withDatabase { database ->
            val dao = database.inventoryLineDao()
            // Marked before, so all pieces are neutral.
            assertEquals(line, dao.findById("line"))
            dao.update(line.copy(neutralCount = 2))
        }
        withDatabase { assertEquals(2, it.inventoryLineDao().findById("line")?.neutralCount) }
    }
}
