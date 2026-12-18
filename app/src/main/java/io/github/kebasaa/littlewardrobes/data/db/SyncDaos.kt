package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** The last change made by [originDevice] that this phone has. */
data class OriginClock(
    val originDevice: String,
    val hlc: Hlc,
)

@Dao
interface ChangeLogDao {
    @Insert
    suspend fun insert(change: ChangeLogEntity)

    /** This phone's version vector (B8). */
    @Query("SELECT originDevice, MAX(hlc) AS hlc FROM ChangeLog GROUP BY originDevice")
    suspend fun versionVector(): List<OriginClock>

    /** At most [limit] changes made by a device later than [after] (null: from the start), in order. */
    @Query(
        """
        SELECT * FROM ChangeLog
        WHERE originDevice = :originDevice AND (:after IS NULL OR hlc > :after)
        ORDER BY hlc LIMIT :limit
        """,
    )
    suspend fun findAfter(originDevice: String, after: Hlc?, limit: Int): List<ChangeLogEntity>
}

@Dao
interface SyncPeerDao {
    /** Adds the peer or replaces what is known about it. */
    @Upsert
    suspend fun save(peer: SyncPeerEntity)

    @Query("SELECT * FROM SyncPeer WHERE deviceId = :deviceId")
    suspend fun findById(deviceId: String): SyncPeerEntity?

    @Query("SELECT * FROM SyncPeer ORDER BY deviceId")
    fun observeAll(): Flow<List<SyncPeerEntity>>
}

@Dao
interface SyncConflictDao {
    @Insert
    suspend fun insert(conflict: SyncConflictEntity)

    @Query("SELECT * FROM SyncConflict WHERE id = :id")
    suspend fun findById(id: Long): SyncConflictEntity?

    /** The conflicts the user has not reviewed yet. */
    @Query("SELECT * FROM SyncConflict WHERE resolvedAt IS NULL ORDER BY id")
    fun observeOpen(): Flow<List<SyncConflictEntity>>

    @Query("UPDATE SyncConflict SET resolvedAt = :resolvedAt WHERE id = :id")
    suspend fun resolve(id: Long, resolvedAt: Instant)
}
