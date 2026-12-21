package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.ColumnInfo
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

/**
 * What this phone knows about syncing with another one. Saved only as a copy of the row that is there: discovery
 * writes [lastSeenAddress], the sync the rest.
 */
@Entity(tableName = Tables.SYNC_PEER)
data class SyncPeerEntity(
    @PrimaryKey val deviceId: String,
    val lastSeenAddress: String? = null,
    /** When the last sync with it ended; null before the first one. */
    val lastSyncAt: Instant? = null,
    /** Not used (B8 "Protocol" says why); [lastSeq] instead. A column cannot be dropped on Android 8. */
    val versionVector: Map<String, Hlc> = emptyMap(),
    /**
     * How far this phone has read that phone's `ChangeLog` (`ChangeBatch.lastSeq`), 0 to start. Since version 3.
     * Set back to 0 after an import has brought back what was deleted here, see `SyncPeerDao.readAllAgain`.
     */
    @ColumnInfo(defaultValue = "0") val lastSeq: Long = 0,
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
