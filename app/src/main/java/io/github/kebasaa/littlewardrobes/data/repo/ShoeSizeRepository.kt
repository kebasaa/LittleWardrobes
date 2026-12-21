package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/** The shoe size a child wears from a day on, as the parents set it. [sizeKey] is e.g. `shoe_eu24`. */
@Serializable
data class ShoeSizeDetails(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val sizeKey: String,
)

val ShoeSizeRecordEntity.details: ShoeSizeDetails get() = ShoeSizeDetails(date, sizeKey)

/** Where the current shoe size comes from. */
sealed interface ShoeSizeBasis {
    /** The foot measured on [date], plus the growth allowance: an estimate (GEN-02). */
    data class FootLength(val date: LocalDate, val footCm: Double) : ShoeSizeBasis

    /** The parents set the size from [date] on, e.g. after trying shoes on. */
    data class SetByParents(val date: LocalDate) : ShoeSizeBasis
}

/** The shoe size a child wears now, and why. */
data class ShoeSizeStatus(val size: ShoeSize, val basis: ShoeSizeBasis) {
    val isEstimate: Boolean get() = basis is ShoeSizeBasis.FootLength
}

/**
 * The current shoe size (INV-14, work_plan.md B10 "Shoes"): the newer of the latest foot length and the latest size the
 * parents set counts. A size set on the day of the foot length or later counts, since the parents tried shoes on; a
 * foot measured later gives the estimate `ShoeSizes.forFootLength`. Null without either, and for a foot too long for
 * the largest size when the parents have set none.
 *
 * @param measurements the child's, in any order; only those with a foot length count.
 * @param records the sizes the parents set, newest first. A size of a newer version of the app is left out.
 */
internal fun currentShoeSize(
    sizes: ShoeSizes,
    measurements: List<MeasurementEntity>,
    records: List<ShoeSizeRecordEntity>,
): ShoeSizeStatus? {
    val record = records.filter { it.sizeKey in sizes }.maxByOrNull { it.date }
    val setSize = record?.let { ShoeSizeStatus(checkNotNull(sizes[it.sizeKey]), ShoeSizeBasis.SetByParents(it.date)) }
    val foot = measurements.filter { it.footCm != null }.maxByOrNull { it.date } ?: return setSize
    if (record != null && !record.date.isBefore(foot.date)) return setSize
    val footCm = foot.footCm ?: return setSize
    val estimated = sizes.forFootLength(footCm) ?: return setSize
    return ShoeSizeStatus(estimated, ShoeSizeBasis.FootLength(foot.date, footCm))
}

/**
 * The shoe sizes of the children (INV-14): the size they wear now, and the history of the sizes the parents set. Each
 * change of size is a new record, so the history stays. There are no shoe reminders.
 */
class ShoeSizeRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val sizes: Deferred<ShoeSizes>,
) {
    /** The sizes the parents set, newest first. */
    fun history(childId: String): Flow<List<ShoeSizeRecordEntity>> =
        database.shoeSizeRecordDao().observeByChild(childId)

    /** The size the child wears now, see [currentShoeSize]. */
    fun status(childId: String): Flow<ShoeSizeStatus?> = combine(
        database.measurementDao().observeByChild(childId),
        history(childId),
    ) { measurements, records -> currentShoeSize(sizes.await(), measurements, records) }
        .distinctUntilChanged()

    /**
     * The size the shoes of the wardrobe open on: the one worn now; without one, the largest size that has shoes,
     * else the smallest size.
     */
    suspend fun startingSize(childId: String): ShoeSize {
        val all = sizes.await()
        status(childId).first()?.let { return it.size }
        val withShoes = database.inventoryLineDao().observeByKind(childId, InventoryKind.SHOES).first()
            .mapNotNull { line -> line.line.sizeKey?.let { all[it] } }
        return withShoes.maxByOrNull { all.indexOf(it.key) } ?: all.all.first()
    }

    /** Sets the size the child wears from [ShoeSizeDetails.date] on. */
    suspend fun create(childId: String, details: ShoeSizeDetails): ShoeSizeRecordEntity =
        writer.add(
            tables.shoeSizeRecords,
            ShoeSizeRecordEntity(uuidV7(), childId, details.date, details.sizeKey),
        )

    /**
     * Corrects a record, writing only what changed between [before], as the form was opened, and [after]. Returns
     * null if the record is no longer there.
     */
    suspend fun update(id: String, before: ShoeSizeDetails, after: ShoeSizeDetails): ShoeSizeRecordEntity? =
        writer.update(tables.shoeSizeRecords, id) { record ->
            record.copy(
                date = if (after.date != before.date) after.date else record.date,
                sizeKey = if (after.sizeKey != before.sizeKey) after.sizeKey else record.sizeKey,
            )
        }

    /** Removes a record from the history (soft delete). Returns false if it is not there. */
    suspend fun remove(id: String): Boolean = writer.remove(tables.shoeSizeRecords, id)

    /** Undoes [remove]. */
    suspend fun restore(id: String): ShoeSizeRecordEntity? = writer.restore(tables.shoeSizeRecords, id)
}
