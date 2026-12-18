package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.time.Instant

// The tables for the sync itself (work_plan.md B3, B8): only on this phone, never synced.

/** The row [rowId] of [tableName] changed at [hlc], made by [originDevice]. Only added to. */
@Entity(tableName = Tables.CHANGE_LOG, indices = [Index("originDevice", "hlc")])
data class ChangeLogEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    /** `table` in B3, which is a reserved word in SQL. One of [Tables]. */
    val tableName: String,
    val rowId: String,
    val originDevice: String,
    val hlc: Hlc,
)

/** What this phone knows about syncing with another one. */
@Entity(tableName = Tables.SYNC_PEER)
data class SyncPeerEntity(
    @PrimaryKey val deviceId: String,
    val lastSeenAddress: String? = null,
    val lastSyncAt: Instant? = null,
    /** The last change received from that phone, by the device that made it. */
    val versionVector: Map<String, Hlc> = emptyMap(),
)

/** A value that lost against a change made at the same time, for the user to review (B8). */
@Entity(
    tableName = Tables.SYNC_CONFLICT,
    indices = [Index("tableName", "rowId"), Index("resolvedAt")],
)
data class SyncConflictEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** `table` in B3, see [ChangeLogEntity.tableName]. */
    val tableName: String,
    val rowId: String,
    val field: String,
    /** Both values as JSON, as in `SyncedTable.fieldsOf`. */
    val keptValue: String,
    val otherValue: String,
    val otherDevice: String,
    val otherHlc: Hlc,
    /** Null until the user has reviewed it. */
    val resolvedAt: Instant? = null,
)
