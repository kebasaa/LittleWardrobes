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
import kotlinx.coroutines.flow.first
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
 * history stays. The newest one by date counts for the current size until a newer height is measured
 * ([SizeRepository]).
 */
class ClothingSizeRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) {
    /** Newest first. */
    fun history(childId: String): Flow<List<ClothingSizeRecordEntity>> =
        database.clothingSizeRecordDao().observeByChild(childId)

    /**
     * Records a size. One that the parents had set in place of the estimate ends with it, as
     * [isEndedBySizeFrom] says.
     *
     * @param source ACCEPTED_PREDICTION if the parents only confirmed what the app suggested.
     */
    suspend fun create(
        childId: String,
        details: ClothingSizeDetails,
        source: ClothingSizeSource = ClothingSizeSource.MANUAL,
    ): ClothingSizeRecordEntity {
        // Read before the transaction, since a Room Flow is not for use inside one.
        val ended = database.sizeOverrideDao().observeByChild(childId).first()
            .filter { it.isEndedBySizeFrom(details.date) }
        return writer.transaction {
            ended.forEach { writer.remove(tables.sizeOverrides, it.id) }
            writer.add(
                tables.clothingSizeRecords,
                ClothingSizeRecordEntity(uuidV7(), childId, details.date, details.sizeKey, source),
            )
        }
    }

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
