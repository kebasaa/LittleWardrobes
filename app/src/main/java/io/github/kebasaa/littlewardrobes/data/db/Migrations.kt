package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// One migration for each change of the schema (work_plan.md Part D). Never change one that was installed on a
// phone. They use plain SQL and not the entities, which describe the newest version only.

/** The number of neutral pieces (XFER-08). Lines that were marked before stay neutral as a whole. */
private val From1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `InventoryLine` ADD COLUMN `neutralCount` INTEGER")
    }
}

/** How far the sync has read the log of each other phone (WP-9.4). Nothing has been read yet. */
private val From2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `SyncPeer` ADD COLUMN `lastSeq` INTEGER NOT NULL DEFAULT 0")
    }
}

internal val AppMigrations: Array<Migration> = arrayOf(From1To2, From2To3)
