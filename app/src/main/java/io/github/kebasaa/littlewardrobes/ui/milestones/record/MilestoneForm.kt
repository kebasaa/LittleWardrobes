package io.github.kebasaa.littlewardrobes.ui.milestones.record

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneDetails
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Why an approximate age cannot be saved. */
internal enum class AgeProblem { MISSING, SECOND_IS_SMALLER, IN_FUTURE }

/** What is in the form. Switching between the date and the age keeps what was entered in the other. */
@Serializable
internal data class MilestoneForm(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    /** The parents remember about which age it was, not the day. */
    val isAge: Boolean = false,
    /** In months, as typed. */
    val ageFrom: String = "",
    /** The end of a range; empty without one. */
    val ageTo: String = "",
    val note: String = "",
    /** IDs of the media assets added since the form was opened. They are attached when it is saved. */
    val addedMedia: List<String> = emptyList(),
    /** Keys of the `GalleryItem`s taken out: IDs of links, or of assets in [addedMedia]. */
    val removedMedia: List<String> = emptyList(),
) {
    private val from: Int? get() = ageFrom.toIntOrNull()
    private val to: Int? get() = ageTo.toIntOrNull()

    /** What the form says now; null if the age cannot be used. */
    val achieved: Achieved?
        get() {
            val from = from
            val to = to
            return when {
                !isAge -> Achieved.OnDate(date)
                from == null || (to != null && to < from) -> null
                else -> Achieved.AtAge(from, to?.takeIf { it > from })
            }
        }

    val details: MilestoneDetails get() = MilestoneDetails(achieved, note.trim().ifEmpty { null })

    /** Null for a date: the field for it says what is wrong. */
    fun ageProblem(birthDate: LocalDate?, today: LocalDate): AgeProblem? {
        if (!isAge) return null
        val from = from ?: return AgeProblem.MISSING
        val to = to ?: from
        return when {
            to < from -> AgeProblem.SECOND_IS_SMALLER
            birthDate != null && to > completedMonths(birthDate, today).coerceAtLeast(0) -> AgeProblem.IN_FUTURE
            else -> null
        }
    }

    fun canBeSaved(birthDate: LocalDate?, today: LocalDate): Boolean =
        if (isAge) ageProblem(birthDate, today) == null else dateProblem(date, birthDate, today) == null

    fun withMedia(assetIds: List<String>): MilestoneForm = copy(
        addedMedia = (addedMedia + assetIds).distinct(),
        // One that was taken out may be added again.
        removedMedia = removedMedia - assetIds.toSet(),
    )

    fun withoutMedia(key: String): MilestoneForm = copy(removedMedia = (removedMedia + key).distinct())
}

/** Digits only: ages are whole months. */
internal fun monthCharacters(text: String): String = text.filter { it.isDigit() }.take(3)

/** @param today the date to start with if the parents choose to enter one. */
internal fun MilestoneDetails.toForm(today: LocalDate): MilestoneForm {
    val form = MilestoneForm(today, note = notes.orEmpty())
    return when (achieved) {
        null -> form
        is Achieved.OnDate -> form.copy(date = achieved.date)
        is Achieved.AtAge -> form.copy(
            isAge = true,
            ageFrom = achieved.fromMonths.toString(),
            ageTo = achieved.toMonths?.toString().orEmpty(),
        )
    }
}

/**
 * What is stored if these are saved although another phone has recorded the same milestone, with
 * [other], while the form was open: the time from here, which the form has asked about, and both notes.
 */
internal fun MilestoneDetails.replacing(other: MilestoneDetails): MilestoneDetails = copy(
    notes = listOfNotNull(other.notes, notes).distinct().joinToString("\n").ifEmpty { null },
)

/** What saving the form does to the photos and videos of the record. */
internal data class MediaChanges(
    /** IDs of media assets. */
    val attach: List<String>,
    /** IDs of links. */
    val detach: List<String>,
)

/** @param attached the photos and videos the record has so far. */
internal fun MilestoneForm.mediaChanges(attached: List<LinkedMedia>): MediaChanges {
    val (detached, kept) = attached.partition { it.linkId in removedMedia }
    val keptAssets = kept.map { it.asset.id }
    return MediaChanges(
        // Choosing one again that is there already changes nothing.
        attach = addedMedia.filter { it !in removedMedia && it !in keptAssets },
        detach = detached.map { it.linkId },
    )
}

/** The photos and videos the form shows: those of the record, then those just added. */
internal fun MilestoneForm.shownMedia(attached: List<LinkedMedia>, added: List<MediaAssetEntity>): List<GalleryItem> {
    val changes = mediaChanges(attached)
    return attached.filter { it.linkId !in changes.detach }.map { it.asGalleryItem() } +
        added.filter { it.id in changes.attach }.map { GalleryItem(it) }
}
