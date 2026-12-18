package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.media.isVideo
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

/** What the parents enter about a photo of their child (TL-05) or another event (TL-04). */
@Serializable
data class TimelineEventDetails(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    /** Null for a photo. */
    val title: String? = null,
    /** For a photo, its caption. */
    val description: String? = null,
    /** For a photo, a measurement of the same day. */
    val measurementId: String? = null,
)

val TimelineEventEntity.details: TimelineEventDetails
    get() = TimelineEventDetails(date, title, description, measurementId)

/** One picture of a child's photo series (TL-06). [eventId] is its entry, which can have several. */
data class SeriesPhoto(
    val eventId: String,
    val linkId: String,
    val asset: MediaAssetEntity,
    val date: LocalDate,
    val caption: String?,
    /** What the parents linked to it, if it was measured on the same day. */
    val measurement: MeasurementEntity?,
)

/**
 * The photos of the children and the other events of their timeline.
 *
 * Removing one keeps its photos and videos attached, so that undoing it brings them back too.
 */
class TimelineEventRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val mediaStore: MediaStore,
) {
    /** Null if there is none, or no longer. */
    fun event(id: String): Flow<TimelineEventEntity?> = database.timelineEventDao().observeById(id)

    /** The photos and videos of an entry, in order. */
    fun media(eventId: String): Flow<List<LinkedMedia>> =
        database.mediaLinkDao().observeByOwner(Tables.TIMELINE_EVENT, eventId)

    /** Photos and videos added in a form that is not saved yet, in the order of [assetIds]. */
    fun addedMedia(assetIds: List<String>): Flow<List<MediaAssetEntity>> =
        if (assetIds.isEmpty()) {
            flowOf(emptyList<MediaAssetEntity>())
        } else {
            combine(assetIds.map { database.mediaAssetDao().observeById(it) }) { it.filterNotNull() }
        }

    /**
     * The photo series of a child, oldest first.
     *
     * The query of the photos reads the entries too, so it also answers anew when only a caption changes.
     * Reading them after it, instead of combining two flows, never shows a photo without its caption for a
     * moment.
     */
    fun photoSeries(childId: String): Flow<List<SeriesPhoto>> = database.mediaLinkDao().observeChildPhotos(childId)
        .map { photos ->
            val events = database.timelineEventDao().observeByChild(childId).first().associateBy { it.id }
            val measurements = database.measurementDao().observeByChild(childId).first().associateBy { it.id }
            photos.filter { !it.media.asset.isVideo }.map { photo ->
                val event = events[photo.media.ownerId]
                SeriesPhoto(
                    eventId = photo.media.ownerId,
                    linkId = photo.media.linkId,
                    asset = photo.media.asset,
                    date = photo.date,
                    caption = event?.description,
                    measurement = event?.measurementId?.let { measurements[it] }?.takeIf { it.date == photo.date },
                )
            }
        }
        .distinctUntilChanged()

    /**
     * Adds photos of a child: one entry for each item of [photos], with the IDs of its media assets.
     * All of them are stored or none.
     *
     * Throws [IllegalArgumentException] if an entry has no photo.
     */
    suspend fun addPhotos(
        childId: String,
        photos: List<Pair<TimelineEventDetails, List<String>>>,
    ): List<TimelineEventEntity> {
        require(photos.isNotEmpty() && photos.all { (_, assets) -> assets.isNotEmpty() }) { "A photo is missing" }
        return writer.transaction {
            photos.map { (details, assets) -> add(childId, TimelineEventType.CHILD_PHOTO, details, assets) }
        }
    }

    /**
     * Adds another event with the photos and videos [attach] (IDs of media assets).
     *
     * Throws [IllegalArgumentException] without a title.
     */
    suspend fun addEvent(
        childId: String,
        details: TimelineEventDetails,
        attach: List<String> = emptyList(),
    ): TimelineEventEntity {
        require(!details.title.isNullOrBlank()) { "An event needs a title" }
        return writer.transaction { add(childId, TimelineEventType.OTHER, details, attach) }
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else
     * stays as it is now, so a change that another phone made in the meantime is kept.
     *
     * @param attach IDs of the media assets to add.
     * @param detach IDs of the links of photos and videos to remove.
     * @return the entry as stored; null if it is no longer there.
     */
    suspend fun update(
        id: String,
        before: TimelineEventDetails,
        after: TimelineEventDetails,
        attach: List<String> = emptyList(),
        detach: List<String> = emptyList(),
    ): TimelineEventEntity? = writer.transaction {
        val saved = writer.update(tables.timelineEvents, id) {
            it.copy(
                date = if (after.date != before.date) after.date else it.date,
                title = if (after.title != before.title) after.title else it.title,
                description = if (after.description != before.description) after.description else it.description,
                measurementId =
                    if (after.measurementId != before.measurementId) after.measurementId else it.measurementId,
            )
        }
        if (saved != null) {
            detach.forEach { mediaStore.detach(it) }
            attachTo(id, attach)
        }
        saved
    }

    /** Removes an entry (soft delete); it keeps its photos. Returns false if it is not there. */
    suspend fun remove(id: String): Boolean = writer.remove(tables.timelineEvents, id)

    /** Undoes [remove]. */
    suspend fun restore(id: String): TimelineEventEntity? = writer.restore(tables.timelineEvents, id)

    private suspend fun add(
        childId: String,
        type: TimelineEventType,
        details: TimelineEventDetails,
        attach: List<String>,
    ): TimelineEventEntity {
        val added = writer.add(
            tables.timelineEvents,
            TimelineEventEntity(
                id = uuidV7(),
                childId = childId,
                date = details.date,
                type = type,
                title = details.title,
                description = details.description,
                measurementId = details.measurementId,
            ),
        )
        attachTo(added.id, attach)
        return added
    }

    private suspend fun attachTo(id: String, assetIds: List<String>) {
        assetIds.forEach { mediaStore.attach(it, Tables.TIMELINE_EVENT, id, MediaRole.PICTURE) }
    }
}
