package io.github.kebasaa.littlewardrobes.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    // Not the column names of a "SELECT *": Android keeps the ones from the first time a query was used, so they
    // would be wrong for the second column that is taken out of a table.
    val columns = rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
        val name = cursor.getColumnIndexOrThrow("name")
        buildList { while (cursor.moveToNext()) add(cursor.getString(name)) }
    }.joinToString { "`$it`" }
    execSQL("INSERT INTO `$table` ($columns) SELECT $columns FROM `Newer`")
    execSQL("DROP TABLE `Newer`")
    indexes.forEach { execSQL(it) }
}

/**
 * Turns a database file into one of version 3, which had no due date or corrected age of a child, no role of a phone,
 * no foot length and no shoe sizes.
 */
internal fun goBackToVersion3(path: String) {
    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.dropColumn("Child", "`dueDate` TEXT")
        db.dropColumn("Child", "`correctedAge` INTEGER")
        db.dropColumn("Device", "`role` TEXT NOT NULL")
        db.dropColumn("Device", "`roleSetAt` TEXT")
        db.dropColumn("Measurement", "`footCm` REAL")
        db.execSQL("DROP TABLE IF EXISTS `ShoeSizeRecord`")
        db.execSQL("UPDATE room_master_table SET identity_hash = 'version 3'")
        db.version = 3
    }
}

/** Turns a database file into one of version 2, which had no `SyncPeer.lastSeq` either. */
internal fun goBackToVersion2(path: String) {
    goBackToVersion3(path)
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

    @Test
    fun version4KeepsEveryPhoneWithFullAccessAndAddsTheShoeSizes() {
        val day = LocalDate.of(2026, 3, 1)
        val child = ChildEntity("child", name = "Anna", birthDate = day)
        val device = DeviceEntity("phone", "Pixel", "phone", pairedAt = Instant.EPOCH)
        val measurement = MeasurementEntity("measurement", "child", day, heightCm = 50.5)
        withDatabase { database ->
            database.childDao().insert(child)
            database.deviceDao().insert(device)
            database.measurementDao().insert(measurement)
        }
        goBackToVersion3(context.getDatabasePath(FILE).path)

        withDatabase { database ->
            // The new columns are empty, and a phone that was paired before has full access.
            assertEquals(child, database.childDao().findById("child"))
            assertNull(database.childDao().findById("child")?.dueDate)
            assertNull(database.childDao().findById("child")?.correctedAge)
            assertEquals(DeviceRole.FULL, database.deviceDao().findById("phone")?.role)
            assertNull(database.deviceDao().findById("phone")?.roleSetAt)
            assertEquals(measurement, database.measurementDao().findById("measurement"))
            assertNull(database.measurementDao().findById("measurement")?.footCm)

            database.childDao().update(child.copy(dueDate = day.plusWeeks(6), correctedAge = false))
            database.deviceDao().update(device.copy(role = DeviceRole.VIEWER, roleSetAt = Instant.EPOCH))
            database.measurementDao().update(measurement.copy(footCm = 8.5))
            database.shoeSizeRecordDao().insert(ShoeSizeRecordEntity("shoes", "child", day, "shoe_eu20", "note"))
        }
        withDatabase { database ->
            assertEquals(day.plusWeeks(6), database.childDao().findById("child")?.dueDate)
            assertEquals(false, database.childDao().findById("child")?.correctedAge)
            assertEquals(DeviceRole.VIEWER, database.deviceDao().findById("phone")?.role)
            assertEquals(Instant.EPOCH, database.deviceDao().findById("phone")?.roleSetAt)
            assertEquals(8.5, database.measurementDao().findById("measurement")?.footCm)
            assertEquals("shoe_eu20", database.shoeSizeRecordDao().findById("shoes")?.sizeKey)
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(FILE).path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val index = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'ShoeSizeRecord' AND sql IS NOT NULL",
                null,
            ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
            assertEquals(listOf("index_ShoeSizeRecord_childId_deletedAt_date"), index)
        }
    }
}
