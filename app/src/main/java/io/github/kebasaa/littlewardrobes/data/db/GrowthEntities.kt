@file:UseSerializers(LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * What was measured on a day (GRO-02). A value that was not measured is null; the repository makes
 * sure that there is at least one.
 */
@Serializable
@Entity(
    tableName = Tables.MEASUREMENT,
    indices = [Index("childId", "deletedAt", "date")],
)
data class MeasurementEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val date: LocalDate,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val headCm: Double? = null,
    val note: String? = null,
    /** The length of the foot in cm, for the shoe size (INV-14). Since version 4. */
    val footCm: Double? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<MeasurementEntity> {
    override fun withSync(sync: SyncMeta): MeasurementEntity = copy(sync = sync)
}

/** The size a child wears from a day on (GRO-06). */
@Serializable
@Entity(
    tableName = Tables.CLOTHING_SIZE_RECORD,
    indices = [Index("childId", "deletedAt", "date")],
)
data class ClothingSizeRecordEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val date: LocalDate,
    /** A size slot, e.g. `eu68`. */
    val sizeKey: String,
    val source: ClothingSizeSource = ClothingSizeSource.MANUAL,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<ClothingSizeRecordEntity> {
    override fun withSync(sync: SyncMeta): ClothingSizeRecordEntity = copy(sync = sync)
}

/**
 * The shoe size a child wears from a day on, set by the parents (INV-14). Like [ClothingSizeRecordEntity] a history:
 * a parent only removes a row, never deletes it. Since version 4.
 */
@Serializable
@Entity(
    tableName = Tables.SHOE_SIZE_RECORD,
    indices = [Index("childId", "deletedAt", "date")],
)
data class ShoeSizeRecordEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    val date: LocalDate,
    /** A shoe size, e.g. `shoe_eu24`. */
    val sizeKey: String,
    val note: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<ShoeSizeRecordEntity> {
    override fun withSync(sync: SyncMeta): ShoeSizeRecordEntity = copy(sync = sync)
}

/** The parents' own size in place of the predicted one, from [validFrom] on (PRED-06). */
@Serializable
@Entity(
    tableName = Tables.SIZE_OVERRIDE,
    indices = [Index("childId", "deletedAt", "validFrom")],
)
data class SizeOverrideEntity(
    @PrimaryKey override val id: String,
    val childId: String,
    /** A size slot, e.g. `eu68`. */
    val sizeKey: String,
    val validFrom: LocalDate,
    val note: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<SizeOverrideEntity> {
    override fun withSync(sync: SyncMeta): SizeOverrideEntity = copy(sync = sync)
}
