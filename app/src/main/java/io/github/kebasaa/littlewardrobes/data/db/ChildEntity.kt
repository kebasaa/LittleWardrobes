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

/**
 * A child, or a baby that is still expected (work_plan.md B11): that one has no [birthDate] and
 * the ID `FixedIds.expectedBaby(pregnancyId, babyIndex)`, which it keeps after the birth.
 */
@Serializable
@Entity(
    tableName = Tables.CHILD,
    indices = [Index("pregnancyId"), Index("photoAssetId"), Index("deletedAt")],
)
data class ChildEntity(
    @PrimaryKey override val id: String,
    val name: String? = null,
    /** Null only for an expected baby. */
    val birthDate: LocalDate? = null,
    val birthWeightG: Int? = null,
    val birthLengthCm: Double? = null,
    val gender: Gender = Gender.NEUTRAL,
    /** Only used if [gender] is NEUTRAL. */
    val referenceSex: ReferenceSex = ReferenceSex.BOTH,
    /** A photo the parents chose. Null: the baby icon is shown. */
    val photoAssetId: String? = null,
    val sizeSystem: SizeSystem = SizeSystem.EU,
    val fourSeasons: Boolean = false,
    val pregnancyId: String? = null,
    /** Which baby of the pregnancy this is, from 1. */
    val babyIndex: Int? = null,
    val sortOrder: Int = 0,
    val archivedAt: Instant? = null,
    /**
     * The due date of a child without a pregnancy record, for the corrected age (GRO-07). The due date of a linked
     * pregnancy counts first; this one is only used without it. Since version 4.
     */
    val dueDate: LocalDate? = null,
    /** Whether the corrected age is used (GRO-07). Null: automatic, i.e. if the child was born early. Since version 4. */
    val correctedAge: Boolean? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<ChildEntity> {
    override fun withSync(sync: SyncMeta): ChildEntity = copy(sync = sync)
}
