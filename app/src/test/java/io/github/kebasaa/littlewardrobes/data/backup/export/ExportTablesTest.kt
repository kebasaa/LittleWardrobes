package io.github.kebasaa.littlewardrobes.data.backup.export

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A new table must not be forgotten: neither left out of the backup, nor given away with another child. */
@RunWith(RobolectricTestRunner::class)
class ExportTablesTest {
    @get:Rule
    val phone = AppDatabaseRule()

    /** The tables that are really in the database. */
    private fun tables(): Set<String> {
        val names = mutableSetOf<String>()
        phone.db.openHelper.writableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { rows ->
            while (rows.moveToNext()) names += rows.getString(0)
        }
        return names.filterNot { ExportTables.isInternal(it) }.toSet()
    }

    /** If this fails: decide for the new table in `ExportTables`, and explain it in `SchemaDocument`. */
    @Test
    fun everyTableIsDecidedFor() {
        val ofAChild = ExportTables.conditions(ExportScope(ExportScope.Kind.CHILD, "id")).keys
        val decided = ofAChild + ExportTables.householdOnly.keys + ExportTables.never.keys

        assertEquals(tables(), decided)
        // Each only once.
        assertEquals(decided.size, ofAChild.size + ExportTables.householdOnly.size + ExportTables.never.size)
    }

    @Test
    fun aPregnancyHasTheSameTablesAsAChild() {
        assertEquals(
            ExportTables.conditions(ExportScope(ExportScope.Kind.CHILD, "id", withPregnancy = true)).keys,
            ExportTables.conditions(ExportScope(ExportScope.Kind.PREGNANCY, "id")).keys,
        )
    }

    /** The synced rows are the family's data, so all of their tables are in the backup. */
    @Test
    fun noSyncedTableIsLeftOutOfTheBackup() {
        val synced = phone.tables.all.map { it.name }.toSet()
        assertEquals(emptySet<String>(), synced intersect ExportTables.never.keys)
    }
}
