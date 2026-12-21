package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/**
 * What the parents enter about a measurement (GRO-02). A value that was not measured is null. The foot length is
 * for the shoe size (INV-14) and has no growth curve.
 */
@Serializable
data class MeasurementDetails(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val headCm: Double? = null,
    val note: String? = null,
    val footCm: Double? = null,
) {
    val hasValue: Boolean get() = heightCm != null || weightKg != null || headCm != null || footCm != null
}

val MeasurementEntity.details: MeasurementDetails
    get() = MeasurementDetails(date, heightCm, weightKg, headCm, note, footCm)

/** A measurement with the photos attached to it (GRO-03). */
data class MeasurementEntry(val measurement: MeasurementEntity, val media: List<LinkedMedia>)

/**
 * The measurements of the children. Birth weight and length are not among them: they belong to the
 * profile (`ChildEntity.birthWeightG` and `birthLengthCm`).
 *
 * Removing one keeps its photos attached, so that undoing it brings them back too.
 */
class MeasurementRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val mediaStore: MediaStore,
) {
    /** Newest first. */
    fun measurements(childId: String): Flow<List<MeasurementEntity>> =
        database.measurementDao().observeByChild(childId)

    /**
     * [measurements] with their photos.
     *
     * The query of the photos reads the measurements too, so it also answers anew when only those
     * change. Reading them after it, instead of combining two flows, never shows a new measurement
     * without its photos for a moment.
     */
    fun history(childId: String): Flow<List<MeasurementEntry>> =
        database.mediaLinkDao().observeByMeasurements(childId)
            .map { media ->
                val mediaById = media.groupBy { it.ownerId }
                measurements(childId).first().map { MeasurementEntry(it, mediaById[it.id].orEmpty()) }
            }
            .distinctUntilChanged()

    /** The photos of one measurement, in order. */
    fun media(measurementId: String): Flow<List<LinkedMedia>> =
        database.mediaLinkDao().observeByOwner(Tables.MEASUREMENT, measurementId)

    /** Photos added in a form that is not saved yet, in the order of [assetIds]. */
    fun photos(assetIds: List<String>): Flow<List<MediaAssetEntity>> =
        if (assetIds.isEmpty()) {
            flowOf(emptyList<MediaAssetEntity>())
        } else {
            combine(assetIds.map { database.mediaAssetDao().observeById(it) }) { it.filterNotNull() }
        }

    /**
     * Adds a measurement with the photos [attach] (IDs of media assets).
     *
     * Throws [IllegalArgumentException] if [details] has no value at all.
     */
    suspend fun create(
        childId: String,
        details: MeasurementDetails,
        attach: List<String> = emptyList(),
    ): MeasurementEntity {
        requireValid(details)
        return writer.transaction {
            val added = writer.add(
                tables.measurements,
                MeasurementEntity(
                    id = uuidV7(),
                    childId = childId,
                    date = details.date,
                    heightCm = details.heightCm,
                    weightKg = details.weightKg,
                    headCm = details.headCm,
                    note = details.note,
                    footCm = details.footCm,
                ),
            )
            attachTo(added.id, attach)
            added
        }
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else
     * stays as it is now, so a change that another phone made in the meantime is kept.
     *
     * Throws [IllegalArgumentException] if [after] has no value at all.
     *
     * @param attach IDs of the media assets to add.
     * @param detach IDs of the links of photos to remove.
     * @return the measurement as stored; null if it is no longer there.
     */
    suspend fun update(
        id: String,
        before: MeasurementDetails,
        after: MeasurementDetails,
        attach: List<String> = emptyList(),
        detach: List<String> = emptyList(),
    ): MeasurementEntity? {
        requireValid(after)
        return writer.transaction {
            val saved = writer.update(tables.measurements, id) { it.changed(before, after) }
            if (saved != null) {
                detach.forEach { mediaStore.detach(it) }
                attachTo(id, attach)
            }
            saved
        }
    }

    /** Removes a measurement from the history (soft delete). Returns false if it is not there. */
    suspend fun remove(id: String): Boolean = writer.remove(tables.measurements, id)

    /** Undoes [remove]. */
    suspend fun restore(id: String): MeasurementEntity? = writer.restore(tables.measurements, id)

    private suspend fun attachTo(id: String, assetIds: List<String>) {
        assetIds.forEach { mediaStore.attach(it, Tables.MEASUREMENT, id, MediaRole.PICTURE) }
    }

    private fun requireValid(details: MeasurementDetails) {
        require(details.hasValue) {
            "A measurement needs a height, a weight, a head circumference or a foot length"
        }
        val values = listOfNotNull(details.heightCm, details.weightKg, details.headCm, details.footCm)
        require(values.all { it > 0 && it.isFinite() }) { "Measured values must be greater than 0" }
    }

    private fun MeasurementEntity.changed(before: MeasurementDetails, after: MeasurementDetails): MeasurementEntity {
        fun <T> merged(field: (MeasurementDetails) -> T, now: T): T =
            if (field(after) != field(before)) field(after) else now

        val row = copy(
            date = merged({ it.date }, date),
            heightCm = merged({ it.heightCm }, heightCm),
            weightKg = merged({ it.weightKg }, weightKg),
            headCm = merged({ it.headCm }, headCm),
            note = merged({ it.note }, note),
            footCm = merged({ it.footCm }, footCm),
        )
        if (row.details.hasValue) return row
        // Another phone has cleared the value that is left in this form: keep what the parents see here.
        return row.copy(
            heightCm = after.heightCm,
            weightKg = after.weightKg,
            headCm = after.headCm,
            footCm = after.footCm,
        )
    }
}
