@file:UseSerializers(LocalDateSerializer::class)

package io.github.kebasaa.littlewardrobes.ui.timeline.events

import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventDetails
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.media.FormMedia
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
    override val addedMedia: List<String> = emptyList(),
    override val removedMedia: List<String> = emptyList(),
    /** The day on which each of [addedMedia] was taken, where the camera noted a possible one. */
    val takenOn: Map<String, LocalDate> = emptyMap(),
) : FormMedia {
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
