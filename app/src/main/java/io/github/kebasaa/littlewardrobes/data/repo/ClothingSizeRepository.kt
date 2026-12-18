package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeSource
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** The size a child wears from a day on. [sizeKey] is a size slot, e.g. `eu68`. */
@Serializable
data class ClothingSizeDetails(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val sizeKey: String,
)

val ClothingSizeRecordEntity.details: ClothingSizeDetails get() = ClothingSizeDetails(date, sizeKey)

/**
 * The clothing sizes the parents recorded (GRO-06). Each change of size is a new record, so the
 * history stays. The newest one by date is the current size, on which the wardrobe opens
 * (`InventoryRepository.recordedSize`).
 */
class ClothingSizeRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) {
    /** Newest first: the first one is the current size. */
    fun history(childId: String): Flow<List<ClothingSizeRecordEntity>> =
        database.clothingSizeRecordDao().observeByChild(childId)

    /** @param source ACCEPTED_PREDICTION if the parents only confirmed what the app suggested. */
    suspend fun create(
        childId: String,
        details: ClothingSizeDetails,
        source: ClothingSizeSource = ClothingSizeSource.MANUAL,
    ): ClothingSizeRecordEntity = writer.add(
        tables.clothingSizeRecords,
        ClothingSizeRecordEntity(uuidV7(), childId, details.date, details.sizeKey, source),
    )

    /**
     * Corrects a record, writing only what changed between [before], as the form was opened, and
     * [after]. A size chosen by the parents is no longer the suggested one. Returns null if the
     * record is no longer there.
     */
    suspend fun update(
        id: String,
        before: ClothingSizeDetails,
        after: ClothingSizeDetails,
    ): ClothingSizeRecordEntity? = writer.update(tables.clothingSizeRecords, id) { record ->
        val hasNewSize = after.sizeKey != before.sizeKey
        record.copy(
            date = if (after.date != before.date) after.date else record.date,
            sizeKey = if (hasNewSize) after.sizeKey else record.sizeKey,
            source = if (hasNewSize) ClothingSizeSource.MANUAL else record.source,
        )
    }

    /** Removes a record from the history (soft delete). Returns false if it is not there. */
    suspend fun remove(id: String): Boolean = writer.remove(tables.clothingSizeRecords, id)

    /** Undoes [remove]. */
    suspend fun restore(id: String): ClothingSizeRecordEntity? = writer.restore(tables.clothingSizeRecords, id)
}
