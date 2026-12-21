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

/**
 * Phase 11 (work_plan.md WP-11.2, WP-11.4, WP-11.5): the due date of a child and the switch for the corrected age,
 * the role of a phone, the length of the foot and the shoe sizes. Every phone that is there keeps full access.
 */
private val From3To4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `Child` ADD COLUMN `dueDate` TEXT")
        db.execSQL("ALTER TABLE `Child` ADD COLUMN `correctedAge` INTEGER")
        db.execSQL("ALTER TABLE `Device` ADD COLUMN `role` TEXT NOT NULL DEFAULT 'FULL'")
        db.execSQL("ALTER TABLE `Device` ADD COLUMN `roleSetAt` TEXT")
        db.execSQL("ALTER TABLE `Measurement` ADD COLUMN `footCm` REAL")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ShoeSizeRecord` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, `sizeKey` TEXT NOT NULL, `note` TEXT, `householdId` TEXT NOT NULL, " +
                "`createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL, `updatedBy` TEXT NOT NULL, `deletedAt` TEXT, " +
                "`fieldClocks` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ShoeSizeRecord_childId_deletedAt_date` " +
                "ON `ShoeSizeRecord` (`childId`, `deletedAt`, `date`)",
        )
    }
}

internal val AppMigrations: Array<Migration> = arrayOf(From1To2, From2To3, From3To4)
