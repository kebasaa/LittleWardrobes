package io.github.kebasaa.littlewardrobes.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's database (work_plan.md B3). Its schema is exported to `app/schemas/`. Every change to
 * it needs a new version, a migration and a migration test (Part D).
 *
 * Synced tables are changed only through `SyncedWriter`, with the tables in [SyncedTables].
 */
@Database(
    entities = [
        HouseholdEntity::class,
        DeviceEntity::class,
        ChildEntity::class,
        PregnancyEntity::class,
        PregnancyEntryEntity::class,
        PregnancyBabyValuesEntity::class,
        InventoryCategoryEntity::class,
        InventoryItemEntity::class,
        InventoryLineEntity::class,
        InventoryTransferEntity::class,
        MeasurementEntity::class,
        ClothingSizeRecordEntity::class,
        SizeOverrideEntity::class,
        ShoeSizeRecordEntity::class,
        MilestoneDefinitionEntity::class,
        MilestoneRecordEntity::class,
        TimelineEventEntity::class,
        MediaAssetEntity::class,
        MediaLinkEntity::class,
        ChangeLogEntity::class,
        SyncPeerEntity::class,
        SyncConflictEntity::class,
        PhotoReminderEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(SyncConverters::class, TimeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun householdDao(): HouseholdDao
    abstract fun deviceDao(): DeviceDao
    abstract fun childDao(): ChildDao
    abstract fun pregnancyDao(): PregnancyDao
    abstract fun pregnancyEntryDao(): PregnancyEntryDao
    abstract fun pregnancyBabyValuesDao(): PregnancyBabyValuesDao
    abstract fun inventoryCategoryDao(): InventoryCategoryDao
    abstract fun inventoryItemDao(): InventoryItemDao
    abstract fun inventoryLineDao(): InventoryLineDao
    abstract fun inventoryTransferDao(): InventoryTransferDao
    abstract fun measurementDao(): MeasurementDao
    abstract fun clothingSizeRecordDao(): ClothingSizeRecordDao
    abstract fun sizeOverrideDao(): SizeOverrideDao
    abstract fun shoeSizeRecordDao(): ShoeSizeRecordDao
    abstract fun milestoneDefinitionDao(): MilestoneDefinitionDao
    abstract fun milestoneRecordDao(): MilestoneRecordDao
    abstract fun timelineEventDao(): TimelineEventDao
    abstract fun mediaAssetDao(): MediaAssetDao
    abstract fun mediaLinkDao(): MediaLinkDao

    // Read only: the timeline and the profile pictures.
    abstract fun timelineDao(): TimelineDao
    abstract fun pictureDao(): PictureDao

    /** What to delete with a child, see `ErasureRepository`. */
    abstract fun erasureDao(): ErasureDao

    // Only on this phone, for the sync.
    abstract fun changeLogDao(): ChangeLogDao
    abstract fun syncPeerDao(): SyncPeerDao
    abstract fun syncConflictDao(): SyncConflictDao

    // Only on this phone: each one decides for itself.
    abstract fun photoReminderDao(): PhotoReminderDao

    companion object {
        private const val FILE = "littlewardrobes.db"

        /** One per app (AppContainer.database). Opens the file with the first query. */
        fun create(context: Context, file: String = FILE): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, file).addMigrations(*AppMigrations).build()
    }
}
