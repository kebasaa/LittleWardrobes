package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// For all DAOs of this package: `findById` also returns removed rows (see SyncedDao), everything
// else only live ones. `observe...` emits again after every change to the tables it reads.

@Dao
interface HouseholdDao : SyncedDao<HouseholdEntity> {
    @Query("SELECT * FROM Household WHERE id = :id")
    override suspend fun findById(id: String): HouseholdEntity?

    /** This phone's household, null before the first change on a new phone. */
    @Query("SELECT * FROM Household WHERE deletedAt IS NULL ORDER BY createdAt LIMIT 1")
    suspend fun findCurrent(): HouseholdEntity?

    @Query("SELECT * FROM Household WHERE deletedAt IS NULL ORDER BY createdAt LIMIT 1")
    fun observeCurrent(): Flow<HouseholdEntity?>
}

@Dao
interface DeviceDao : SyncedDao<DeviceEntity> {
    @Query("SELECT * FROM Device WHERE id = :id")
    override suspend fun findById(id: String): DeviceEntity?

    @Query("SELECT * FROM Device WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<DeviceEntity?>

    /** Includes the revoked ones. */
    @Query("SELECT * FROM Device WHERE deletedAt IS NULL ORDER BY pairedAt, id")
    fun observeAll(): Flow<List<DeviceEntity>>

    /** The phones with viewing only (SYNC-15). */
    @Query("SELECT * FROM Device WHERE deletedAt IS NULL AND role = 'VIEWER'")
    suspend fun findViewers(): List<DeviceEntity>
}
