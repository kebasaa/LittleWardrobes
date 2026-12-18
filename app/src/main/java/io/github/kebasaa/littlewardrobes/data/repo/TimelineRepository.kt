package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * An entry of the timeline with the record it shows, where [row] does not say everything. All three
 * are null for an entry of another kind.
 */
data class TimelineEntry(
    val row: TimelineRow,
    val measurement: MeasurementEntity? = null,
    val size: ClothingSizeRecordEntity? = null,
    val milestone: MilestoneRecordEntity? = null,
)

/**
 * The unified timeline (TL-01): a view of the records that the features own, never a copy of them
 * (work_plan.md B3). Every change is made through the repository of the feature.
 */
class TimelineRepository(
    private val database: AppDatabase,
    private val measurements: MeasurementRepository,
    private val clothingSizes: ClothingSizeRepository,
    private val milestones: MilestoneRepository,
    private val timelineEvents: TimelineEventRepository,
) {
    /**
     * Everything recorded for a child, newest first.
     *
     * The query of the timeline reads the tables of all these records, so it also answers anew when
     * only a measured value changes. Reading them after it, instead of combining the flows, never
     * shows an entry without its record for a moment.
     */
    fun entries(childId: String): Flow<List<TimelineEntry>> = database.timelineDao().observeByChild(childId)
        .map { rows ->
            val measured = measurements.measurements(childId).first().associateBy { it.id }
            val sizes = clothingSizes.history(childId).first().associateBy { it.id }
            val reached = milestones.records(childId).first().associateBy { it.id }
            rows.map { TimelineEntry(it, measured[it.id], sizes[it.id], reached[it.id]) }
        }
        .distinctUntilChanged()

    /** The picture or video that `TimelineRow.thumbnailAssetId` names. */
    fun picture(assetId: String): Flow<MediaAssetEntity?> = database.mediaAssetDao().observeById(assetId)

    /**
     * Undoes the removal of the record [id] in the form of its feature. The forms pass on only the
     * ID, which no two tables share, so it is looked for in each. Returns false if it is in none.
     */
    suspend fun restore(id: String): Boolean =
        measurements.restore(id) != null ||
            clothingSizes.restore(id) != null ||
            milestones.restore(id) != null ||
            timelineEvents.restore(id) != null
}
