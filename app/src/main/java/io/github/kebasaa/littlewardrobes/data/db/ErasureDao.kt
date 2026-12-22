package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query

/**
 * What belongs to a child or a pregnancy, for deleting it for good (`ErasureRepository`). Unlike the other
 * DAOs, every query but [hasRecordsBeforeBirth] also finds the rows that are removed already.
 */
@Dao
interface ErasureDao {
    @Query("SELECT id FROM InventoryCategory WHERE childId = :childId")
    suspend fun inventoryCategories(childId: String): List<String>

    @Query("SELECT id FROM InventoryItem WHERE childId = :childId")
    suspend fun inventoryItems(childId: String): List<String>

    @Query("SELECT id FROM InventoryLine WHERE childId = :childId")
    suspend fun inventoryLines(childId: String): List<String>

    @Query("SELECT id FROM InventoryTransfer WHERE fromChildId = :childId OR toChildId = :childId")
    suspend fun inventoryTransfers(childId: String): List<String>

    @Query("SELECT id FROM Measurement WHERE childId = :childId")
    suspend fun measurements(childId: String): List<String>

    @Query("SELECT id FROM ClothingSizeRecord WHERE childId = :childId")
    suspend fun clothingSizeRecords(childId: String): List<String>

    @Query("SELECT id FROM SizeOverride WHERE childId = :childId")
    suspend fun sizeOverrides(childId: String): List<String>

    @Query("SELECT id FROM ShoeSizeRecord WHERE childId = :childId")
    suspend fun shoeSizeRecords(childId: String): List<String>

    @Query("SELECT id FROM MilestoneRecord WHERE childId = :childId")
    suspend fun milestoneRecords(childId: String): List<String>

    @Query("SELECT id FROM TimelineEvent WHERE childId = :childId")
    suspend fun timelineEvents(childId: String): List<String>

    /** The children and expected babies of a pregnancy, also those that are set aside. */
    @Query("SELECT * FROM Child WHERE pregnancyId = :pregnancyId")
    suspend fun childrenOf(pregnancyId: String): List<ChildEntity>

    @Query("SELECT id FROM PregnancyEntry WHERE pregnancyId = :pregnancyId")
    suspend fun pregnancyEntries(pregnancyId: String): List<String>

    @Query("SELECT id FROM PregnancyBabyValues WHERE entryId = :entryId")
    suspend fun babyValues(entryId: String): List<String>

    /** The values of one baby in all entries of a pregnancy. */
    @Query(
        """
        SELECT baby.id FROM PregnancyBabyValues AS baby
        JOIN PregnancyEntry AS entry ON entry.id = baby.entryId
        WHERE entry.pregnancyId = :pregnancyId AND baby.babyIndex = :babyIndex
        """,
    )
    suspend fun babyValuesOf(pregnancyId: String, babyIndex: Int): List<String>

    /** Whether there is a wardrobe or a value of a check-up of a baby that is not born, and is not removed. */
    @Query(
        """
        SELECT EXISTS (SELECT 1 FROM InventoryLine WHERE childId = :babyId AND deletedAt IS NULL)
            OR EXISTS (
                SELECT 1 FROM PregnancyBabyValues AS baby
                JOIN PregnancyEntry AS entry ON entry.id = baby.entryId
                WHERE entry.pregnancyId = :pregnancyId AND baby.babyIndex = :babyIndex
                    AND baby.deletedAt IS NULL AND entry.deletedAt IS NULL
            )
        """,
    )
    suspend fun hasRecordsBeforeBirth(babyId: String, pregnancyId: String, babyIndex: Int?): Boolean

    /** The links of the photos, videos and reports of a record. [ownerTable]: [Tables]. */
    @Query("SELECT * FROM MediaLink WHERE ownerTable = :ownerTable AND ownerId = :ownerId")
    suspend fun mediaLinks(ownerTable: String, ownerId: String): List<MediaLinkEntity>

    // Only on this phone: deleted directly.

    @Query("DELETE FROM PhotoReminder WHERE childId = :childId")
    suspend fun deletePhotoReminder(childId: String)

    /** The values of a row that two phones had changed. */
    @Query("DELETE FROM SyncConflict WHERE tableName = :tableName AND rowId = :rowId")
    suspend fun deleteConflicts(tableName: String, rowId: String)
}
