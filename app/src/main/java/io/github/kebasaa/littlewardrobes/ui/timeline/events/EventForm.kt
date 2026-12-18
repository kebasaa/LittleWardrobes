@file:UseSerializers(LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.ui.timeline.events

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventDetails
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** What is in the form of a child photo or another event, saved or not. */
@Serializable
data class EventForm(
    /** Null: the day on which the new photos were taken, or today if they do not say. */
    val chosenDate: LocalDate?,
    val title: String = "",
    /** For a photo, its caption. */
    val description: String = "",
    val measurementId: String? = null,
    /** IDs of the media assets added since the form was opened. They are attached when it is saved. */
    val addedMedia: List<String> = emptyList(),
    /** Keys of the `GalleryItem`s taken out: IDs of links, or of assets in [addedMedia]. */
    val removedMedia: List<String> = emptyList(),
    /** The day on which each of [addedMedia] was taken, where the camera noted a possible one. */
    val takenOn: Map<String, LocalDate> = emptyMap(),
) {
    private val newMedia: List<String> get() = addedMedia - removedMedia.toSet()

    fun date(today: LocalDate): LocalDate = chosenDate ?: newMedia.firstNotNullOfOrNull { takenOn[it] } ?: today

    /**
     * The new photos are of several days and no date was chosen: saving makes an entry for each day.
     * Not if any photo does not know its day, since it could only be guessed.
     */
    val isOfSeveralDays: Boolean
        get() = chosenDate == null && newMedia.all { it in takenOn } &&
            newMedia.distinctBy { takenOn[it] }.size > 1

    fun details(today: LocalDate): TimelineEventDetails = TimelineEventDetails(
        date = date(today),
        title = title.trim().ifEmpty { null },
        description = description.trim().ifEmpty { null },
        measurementId = measurementId,
    )

    /** The entries of new photos, oldest first, with the IDs of their assets. */
    fun photoEntries(today: LocalDate): List<Pair<TimelineEventDetails, List<String>>> {
        val details = details(today)
        if (!isOfSeveralDays) return listOf(details to newMedia)
        return newMedia.groupBy { takenOn.getValue(it) }.entries
            .sortedBy { it.key }
            .map { (day, photos) -> details.copy(date = day, measurementId = null) to photos }
    }

    fun withMedia(assets: List<MediaAssetEntity>, birthDate: LocalDate?, today: LocalDate): EventForm {
        val ids = assets.map { it.id }
        val days = assets.mapNotNull { asset ->
            asset.takenAt?.toLocalDate()
                // E.g. of a camera whose clock was never set.
                ?.takeIf { dateProblem(it, birthDate, today) == null }
                ?.let { asset.id to it }
        }
        return copy(
            addedMedia = (addedMedia + ids).distinct(),
            // One that was taken out may be added again.
            removedMedia = removedMedia - ids.toSet(),
            takenOn = takenOn + days,
        )
    }

    fun withoutMedia(key: String): EventForm = copy(removedMedia = (removedMedia + key).distinct())

    fun withEarlierMedia(): EventForm = copy(removedMedia = emptyList())
}

fun TimelineEventDetails.toForm(): EventForm = EventForm(
    chosenDate = date,
    title = title.orEmpty(),
    description = description.orEmpty(),
    measurementId = measurementId,
)

/** What saving the form does to the photos and videos of the entry. */
data class MediaChanges(
    /** IDs of media assets. */
    val attach: List<String>,
    /** IDs of links. */
    val detach: List<String>,
)

/** @param attached the photos and videos the entry has so far. */
fun EventForm.mediaChanges(attached: List<LinkedMedia>): MediaChanges {
    val (detached, kept) = attached.partition { it.linkId in removedMedia }
    val keptAssets = kept.map { it.asset.id }
    return MediaChanges(
        // Choosing one again that is there already changes nothing.
        attach = addedMedia.filter { it !in removedMedia && it !in keptAssets },
        detach = detached.map { it.linkId },
    )
}

/** What the form shows: the photos and videos of the entry, then those just added. */
fun EventForm.shownMedia(attached: List<LinkedMedia>, added: List<MediaAssetEntity>): List<GalleryItem> {
    val changes = mediaChanges(attached)
    return attached.filter { it.linkId !in changes.detach }.map { it.asGalleryItem() } +
        added.filter { it.id in changes.attach }.map { GalleryItem(it) }
}
