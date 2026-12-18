@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** A milestone the parents defined (MS-03), for all children. Built-in ones are in the assets. */
@Serializable
@Entity(tableName = Tables.MILESTONE_DEFINITION, indices = [Index("deletedAt")])
data class MilestoneDefinitionEntity(
    @PrimaryKey override val id: String,
    val domain: MilestoneDomain,
    val name: String,
    val notes: String? = null,
    /** No longer offered; records of it stay. */
    val archivedAt: Instant? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<MilestoneDefinitionEntity> {
    override fun withSync(sync: SyncMeta): MilestoneDefinitionEntity = copy(sync = sync)
}

/**
 * A milestone a child reached (MS-02): either on a [date] or at about [approxAgeMonths]. The
 * repository makes sure that exactly one of them is set.
 */
@Serializable
@Entity(
    tableName = Tables.MILESTONE_RECORD,
    indices = [Index("childId", "deletedAt", "date"), Index("definitionKey")],
)
data class MilestoneRecordEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    /** [builtInKey] or [customKey]. */
    val definitionKey: String,
    val date: LocalDate? = null,
    val approxAgeMonths: Int? = null,
    /** For "between [approxAgeMonths] and this many months": only set with it, never smaller. */
    val approxAgeMonthsTo: Int? = null,
    val notes: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<MilestoneRecordEntity> {
    override fun withSync(sync: SyncMeta): MilestoneRecordEntity = copy(sync = sync)

    companion object {
        /** The [definitionKey] of a milestone of the catalogue, e.g. `builtin:gross.walk_alone`. */
        fun builtInKey(key: String): String = "builtin:$key"

        /** The [definitionKey] of a [MilestoneDefinitionEntity]. */
        fun customKey(definitionId: String): String = "custom:$definitionId"
    }
}

/** A photo of the child, or another event (TL-04, TL-05). */
@Serializable
@Entity(
    tableName = Tables.TIMELINE_EVENT,
    indices = [Index("childId", "deletedAt", "date"), Index("measurementId")],
)
data class TimelineEventEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val date: LocalDate,
    val type: TimelineEventType,
    val title: String? = null,
    /** For a photo, its caption. */
    val description: String? = null,
    /** For a photo, a measurement of the same day. */
    val measurementId: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<TimelineEventEntity> {
    override fun withSync(sync: SyncMeta): TimelineEventEntity = copy(sync = sync)
}

/**
 * "Time for a new photo" (TL-07). Only on this phone, never synced: each parent decides for their own
 * phone. At most one for each child.
 */
@Entity(tableName = Tables.PHOTO_REMINDER)
data class PhotoReminderEntity(
    @PrimaryKey val childId: String,
    /** `PhotoInterval.days`, which stands for the interval: 30 is every month, not every 30 days. */
    val intervalDays: Int,
    /** No reminder before this day. A photo added in the meantime makes it later, see `dueDate`. */
    val nextDue: LocalDate,
    val enabled: Boolean = false,
)
