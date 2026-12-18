@file:UseSerializers(LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** A pregnancy (work_plan.md B11). Its babies are [ChildEntity] rows that point to it. */
@Serializable
@Entity(tableName = Tables.PREGNANCY, indices = [Index("deletedAt")])
data class PregnancyEntity(
    @PrimaryKey override val id: String,
    val dueDate: LocalDate? = null,
    val dueDateBasis: DueDateBasis? = null,
    val babyCount: Int = 1,
    val status: PregnancyStatus = PregnancyStatus.ONGOING,
    val endDate: LocalDate? = null,
    val note: String? = null,
    val sortOrder: Int = 0,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<PregnancyEntity> {
    override fun withSync(sync: SyncMeta): PregnancyEntity = copy(sync = sync)
}

/** A check-up, ultrasound, test or other moment, with the mother's values (PREG-03, PREG-05). */
@Serializable
@Entity(
    tableName = Tables.PREGNANCY_ENTRY,
    indices = [Index("pregnancyId", "deletedAt", "date")],
)
data class PregnancyEntryEntity(
    @PrimaryKey override val id: String,
    val pregnancyId: String,
    val date: LocalDate,
    val kind: PregnancyEntryKind,
    val title: String? = null,
    /** The practitioner or the place. */
    val provider: String? = null,
    val notes: String? = null,
    val motherWeightKg: Double? = null,
    val bloodPressureSystolic: Int? = null,
    val bloodPressureDiastolic: Int? = null,
    val fundalHeightCm: Double? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<PregnancyEntryEntity> {
    override fun withSync(sync: SyncMeta): PregnancyEntryEntity = copy(sync = sync)
}

/**
 * The values of one baby in an entry (PREG-05, PREG-06). The [id] is
 * `FixedIds.pregnancyBabyValues(entryId, babyIndex)`, so there is one row per baby and entry;
 * [entryId] and [babyIndex] never change.
 */
@Serializable
@Entity(
    tableName = Tables.PREGNANCY_BABY_VALUES,
    indices = [Index("entryId", "deletedAt", "babyIndex")],
)
data class PregnancyBabyValuesEntity(
    @PrimaryKey override val id: String,
    val entryId: String,
    /** From 1, as in [ChildEntity.babyIndex]. */
    val babyIndex: Int,
    val heartRateBpm: Int? = null,
    val estimatedWeightG: Int? = null,
    val crownRumpMm: Double? = null,
    val biparietalMm: Double? = null,
    val headCircumferenceMm: Double? = null,
    val abdominalCircumferenceMm: Double? = null,
    val femurLengthMm: Double? = null,
    /** In the parents' words. */
    val position: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<PregnancyBabyValuesEntity> {
    override fun withSync(sync: SyncMeta): PregnancyBabyValuesEntity = copy(sync = sync)
}
