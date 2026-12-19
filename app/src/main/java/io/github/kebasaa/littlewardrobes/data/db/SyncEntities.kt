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
    /** Not used: the sync needs how far that phone's log was read (`ChangeBatch.lastSeq`), WP-9.4 adds it. */
    val versionVector: Map<String, Hlc> = emptyMap(),
)

/**
 * Something for the user to decide after a merge (B8): a value that lost against a change made at the same
 * time, or, with the field [ERASED], a child or pregnancy that another phone deleted for good. Of a deletion,
 * [otherHlc] says which one it was, and [resolvedAt] that the user chose to keep the profile here.
 */
@Entity(
    tableName = Tables.SYNC_CONFLICT,
    indices = [Index("tableName", "rowId"), Index("resolvedAt")],
)
data class SyncConflictEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** `table` in B3, see [ChangeLogEntity.tableName]. */
    val tableName: String,
    val rowId: String,
    /** The name of the field, or of fields that count as one (`MergeRules.groups`). */
    val field: String,
    /** Both values as JSON, as in `SyncedTable.fieldsOf`; for a group, an object with its fields. */
    val keptValue: String,
    val otherValue: String,
    val otherDevice: String,
    val otherHlc: Hlc,
    /** Null until the user has reviewed it. */
    val resolvedAt: Instant? = null,
) {
    companion object {
        /** In place of a field. The queries of [SyncConflictDao] have it as text. */
        const val ERASED = "erased"
    }
}
