package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
interface ChangeLogDao {
    @Insert
    suspend fun insert(change: ChangeLogEntity)

    /**
     * At most [limit] changes made by a device later than [after] (null: from the start), in order. Only the tests
     * look at the log like this: the sync reads along [findAfterSeq] (B8).
     */
    @Query(
        """
        SELECT * FROM ChangeLog
        WHERE originDevice = :originDevice AND (:after IS NULL OR hlc > :after)
        ORDER BY hlc LIMIT :limit
        """,
    )
    suspend fun findAfter(originDevice: String, after: Hlc?, limit: Int): List<ChangeLogEntity>

    /** At most [limit] entries made after [seq] on this phone, whoever made the changes. */
    @Query("SELECT * FROM ChangeLog WHERE seq > :seq ORDER BY seq LIMIT :limit")
    suspend fun findAfterSeq(seq: Long, limit: Int): List<ChangeLogEntity>

    /** The last entry of each of these rows; those without any are left out. At most a few hundred at a time. */
    @Query(
        """
        SELECT * FROM ChangeLog
        WHERE seq IN (SELECT MAX(seq) FROM ChangeLog WHERE rowId IN (:rowIds) GROUP BY tableName, rowId)
        """,
    )
    suspend fun findLast(rowIds: List<String>): List<ChangeLogEntity>

    /**
     * Repeats the last entry of each device for each row at the end of the log, in the same order, so that the other
     * phones read them once more, wherever they are in it. Reading something twice does no harm.
     */
    @Query(
        """
        INSERT INTO ChangeLog (tableName, rowId, originDevice, hlc)
        SELECT tableName, rowId, originDevice, hlc FROM ChangeLog
        WHERE seq IN (SELECT MAX(seq) FROM ChangeLog GROUP BY tableName, rowId, originDevice)
        ORDER BY seq
        """,
    )
    suspend fun repeatAll()

    /** The number of the last change; a new one after every change, made here or received. */
    @Query("SELECT MAX(seq) FROM ChangeLog")
    fun observeLastSeq(): Flow<Long?>

    @Query("SELECT EXISTS (SELECT 1 FROM ChangeLog WHERE tableName = :tableName AND rowId = :rowId AND hlc = :hlc)")
    suspend fun contains(tableName: String, rowId: String, hlc: Hlc): Boolean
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

    /**
     * The changes of every other phone are read again from the start with the next sync. After an import that
     * brought back a child or pregnancy deleted here: what this phone refused for it since is sent again.
     */
    @Query("UPDATE SyncPeer SET lastSeq = 0")
    suspend fun readAllAgain()

    /** As [readAllAgain], for one phone: what was refused from it while it had viewing only is sent again. */
    @Query("UPDATE SyncPeer SET lastSeq = 0 WHERE deviceId = :deviceId")
    suspend fun readAgain(deviceId: String)
}

@Dao
interface SyncConflictDao {
    @Insert
    suspend fun insert(conflict: SyncConflictEntity)

    /** All of them, also the answered ones and the deletions. */
    @Query("SELECT * FROM SyncConflict ORDER BY id")
    suspend fun findAll(): List<SyncConflictEntity>

    @Query("SELECT * FROM SyncConflict WHERE id = :id")
    suspend fun findById(id: Long): SyncConflictEntity?

    /** The conflicts the user has not reviewed yet. Not the deletions: `DeletionQuestionRepository`. */
    @Query("SELECT * FROM SyncConflict WHERE resolvedAt IS NULL AND field != 'erased' ORDER BY id")
    fun observeOpen(): Flow<List<SyncConflictEntity>>

    /** The children and pregnancies that another phone deleted for good, also the answered ones. */
    @Query("SELECT * FROM SyncConflict WHERE field = 'erased' ORDER BY id")
    fun observeErasures(): Flow<List<SyncConflictEntity>>

    /** As [observeErasures]. */
    @Query("SELECT * FROM SyncConflict WHERE field = 'erased' ORDER BY id")
    suspend fun findErasures(): List<SyncConflictEntity>

    @Query("UPDATE SyncConflict SET resolvedAt = :resolvedAt WHERE id = :id")
    suspend fun resolve(id: Long, resolvedAt: Instant)
}
