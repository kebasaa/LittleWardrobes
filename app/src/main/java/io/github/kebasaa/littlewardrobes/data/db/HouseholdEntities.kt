@file:UseSerializers(InstantSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

// How the tables are made (work_plan.md B3), for all entities of this package:
// - The indices start with the column the queries look up, then `deletedAt`, then the date. An index
//   on `deletedAt` alone is only on small tables that are listed as a whole: almost all rows are
//   live, and SQLite would choose it over the useful ones.
// - References between tables are plain ID columns without SQL foreign key constraints: a sync may
//   bring a row before the one it refers to, and removed rows stay in the database.

/** The family. Made on each phone by [DatabaseSyncStore], before its first other row. */
@Serializable
@Entity(tableName = Tables.HOUSEHOLD, indices = [Index("deletedAt")])
data class HouseholdEntity(
    @PrimaryKey override val id: String,
    /** Null until the parents name it. */
    val name: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<HouseholdEntity> {
    override fun withSync(sync: SyncMeta): HouseholdEntity = copy(sync = sync)
}

/**
 * A phone of the household (SYNC-04, SYNC-06). The [id] is its device ID, the one in `updatedBy`
 * and in [SyncPeerEntity], so all phones have the same row for it. Which of them is this phone is
 * known only to `LocalDevice`.
 */
@Serializable
@Entity(tableName = Tables.DEVICE, indices = [Index("deletedAt")])
data class DeviceEntity(
    @PrimaryKey override val id: String,
    val name: String,
    val certificateFingerprint: String,
    val pairedAt: Instant,
    /** When the trust was withdrawn, null while the phone is paired. */
    val revokedAt: Instant? = null,
    /**
     * What the phone may do (SYNC-15). Like [pairedAt] and [revokedAt] it is never taken from the phone itself; of
     * two versions, the one with the later [roleSetAt] counts. Since version 4.
     */
    val role: DeviceRole = DeviceRole.FULL,
    /** When a phone with full access set [role]. Null: never set, the phone was paired with full access. */
    val roleSetAt: Instant? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<DeviceEntity> {
    override fun withSync(sync: SyncMeta): DeviceEntity = copy(sync = sync)
}
