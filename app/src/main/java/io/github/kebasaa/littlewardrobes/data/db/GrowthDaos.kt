package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MeasurementDao : SyncedDao<MeasurementEntity> {
    @Query("SELECT * FROM Measurement WHERE id = :id")
    override suspend fun findById(id: String): MeasurementEntity?

    @Query("SELECT * FROM Measurement WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<MeasurementEntity?>

    /** Newest first. */
    @Query(
        """
        SELECT * FROM Measurement
        WHERE childId = :childId AND deletedAt IS NULL
        ORDER BY date DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<MeasurementEntity>>
}

@Dao
interface ClothingSizeRecordDao : SyncedDao<ClothingSizeRecordEntity> {
    @Query("SELECT * FROM ClothingSizeRecord WHERE id = :id")
    override suspend fun findById(id: String): ClothingSizeRecordEntity?

    @Query("SELECT * FROM ClothingSizeRecord WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<ClothingSizeRecordEntity?>

    /** Newest first. */
    @Query(
        """
        SELECT * FROM ClothingSizeRecord
        WHERE childId = :childId AND deletedAt IS NULL
        ORDER BY date DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<ClothingSizeRecordEntity>>
}

@Dao
interface ShoeSizeRecordDao : SyncedDao<ShoeSizeRecordEntity> {
    @Query("SELECT * FROM ShoeSizeRecord WHERE id = :id")
    override suspend fun findById(id: String): ShoeSizeRecordEntity?

    @Query("SELECT * FROM ShoeSizeRecord WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<ShoeSizeRecordEntity?>

    /** Newest first. */
    @Query(
        """
        SELECT * FROM ShoeSizeRecord
        WHERE childId = :childId AND deletedAt IS NULL
        ORDER BY date DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<ShoeSizeRecordEntity>>
}

@Dao
interface SizeOverrideDao : SyncedDao<SizeOverrideEntity> {
    @Query("SELECT * FROM SizeOverride WHERE id = :id")
    override suspend fun findById(id: String): SizeOverrideEntity?

    @Query("SELECT * FROM SizeOverride WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<SizeOverrideEntity?>

    /** Newest first. */
    @Query(
        """
        SELECT * FROM SizeOverride
        WHERE childId = :childId AND deletedAt IS NULL
        ORDER BY validFrom DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<SizeOverrideEntity>>
}
