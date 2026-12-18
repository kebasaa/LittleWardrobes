package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.EntryMediaChanges
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** The fields of one baby, as typed. */
@Serializable
internal data class BabyForm(
    val values: Map<PregnancyValue, String> = emptyMap(),
    val position: String = "",
) {
    val details: BabyValues
        get() = BabyValues(
            heartRateBpm = values.read(PregnancyValue.HEART_RATE)?.toInt(),
            estimatedWeightG = values.read(PregnancyValue.ESTIMATED_WEIGHT)?.toInt(),
            crownRumpMm = values.read(PregnancyValue.CROWN_RUMP),
            biparietalMm = values.read(PregnancyValue.BIPARIETAL),
            headCircumferenceMm = values.read(PregnancyValue.HEAD),
            abdominalCircumferenceMm = values.read(PregnancyValue.ABDOMINAL),
            femurLengthMm = values.read(PregnancyValue.FEMUR),
            position = position.trim().ifEmpty { null },
        )
}

/** A picture, video or report added in the form, before it is saved. */
@Serializable
internal data class AddedMedia(val assetId: String, val role: MediaRole) {
    /** The key of its `GalleryItem`: the same file can be added as a picture and as a report. */
    val key: String get() = "${role.name}:$assetId"
}

/** What is in the form of an entry. Only the date and the kind are always there. */
@Serializable
internal data class EntryForm(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val kind: PregnancyEntryKind = PregnancyEntryKind.CHECKUP,
    val title: String = "",
    val provider: String = "",
    val notes: String = "",
    /** The mother's values, as typed. */
    val mother: Map<PregnancyValue, String> = emptyMap(),
    /** By the number of the baby, from 1. */
    val babies: Map<Int, BabyForm> = emptyMap(),
    /** Added since the form was opened. They are attached when it is saved. */
    val addedMedia: List<AddedMedia> = emptyList(),
    /** Keys of the `GalleryItem`s taken out: IDs of links, or [AddedMedia.key]. */
    val removedMedia: List<String> = emptyList(),
    /** The captions typed since the form was opened, by the key of the `GalleryItem`. */
    val captions: Map<String, String> = emptyMap(),
) {
    /** What is in the form now, leaving out what is no number. */
    val details: PregnancyEntryDetails
        get() = PregnancyEntryDetails(
            date = date,
            kind = kind,
            title = title.trim().ifEmpty { null },
            provider = provider.trim().ifEmpty { null },
            notes = notes.trim().ifEmpty { null },
            motherWeightKg = mother.read(PregnancyValue.MOTHER_WEIGHT),
            bloodPressureSystolic = mother.read(PregnancyValue.SYSTOLIC)?.toInt(),
            bloodPressureDiastolic = mother.read(PregnancyValue.DIASTOLIC)?.toInt(),
            fundalHeightCm = mother.read(PregnancyValue.FUNDAL_HEIGHT),
            babies = babies.mapValues { (_, baby) -> baby.details }.filterValues { !it.isEmpty },
        )

    fun canBeSaved(today: LocalDate): Boolean = dateProblem(date, birthDate = null, today = today) == null &&
        !mother.hasInvalid() &&
        babies.values.none { it.values.hasInvalid() }

    fun babyOf(index: Int): BabyForm = babies[index] ?: BabyForm()

    fun withBaby(index: Int, baby: BabyForm): EntryForm = copy(babies = babies + (index to baby))

    fun withMedia(assetIds: List<String>, role: MediaRole): EntryForm {
        val added = assetIds.map { AddedMedia(it, role) }
        return copy(
            addedMedia = (addedMedia + added).distinct(),
            // One that was taken out may be added again.
            removedMedia = removedMedia - added.map { it.key }.toSet(),
        )
    }

    fun withoutMedia(key: String): EntryForm = copy(removedMedia = (removedMedia + key).distinct())

    fun withCaption(key: String, caption: String): EntryForm = copy(captions = captions + (key to caption))
}

private fun Map<PregnancyValue, String>.read(value: PregnancyValue): Double? = this[value]?.let { value.read(it) }

/** Something is typed that cannot be meant. */
internal fun Map<PregnancyValue, String>.isInvalid(value: PregnancyValue): Boolean =
    !this[value].isNullOrBlank() && read(value) == null

internal fun Map<PregnancyValue, String>.hasInvalid(): Boolean = keys.any { isInvalid(it) }

internal fun PregnancyEntryDetails.toForm(): EntryForm {
    val entry = this
    return EntryForm(
        date = date,
        kind = kind,
        title = title.orEmpty(),
        provider = provider.orEmpty(),
        notes = notes.orEmpty(),
        mother = textsOf(PregnancyValue.OF_MOTHER) { entry.numberOf(it) },
        babies = babies.mapValues { (_, baby) ->
            BabyForm(textsOf(PregnancyValue.OF_BABY) { baby.numberOf(it) }, baby.position.orEmpty())
        },
    )
}

private fun textsOf(
    values: List<PregnancyValue>,
    numberOf: (PregnancyValue) -> Double?,
): Map<PregnancyValue, String> =
    values.mapNotNull { value -> numberOf(value)?.let { value to formatNumber(it) } }.toMap()

/** What saving the form does. [attached] are the pictures, videos and reports the entry has so far. */
internal fun EntryForm.mediaChanges(attached: List<LinkedMedia>): EntryMediaChanges {
    val (detached, kept) = attached.partition { it.linkId in removedMedia }
    val keptMedia = kept.map { AddedMedia(it.asset.id, it.role) }
    return EntryMediaChanges(
        // Choosing one again that is there already changes nothing.
        attach = addedMedia.filter { it.key !in removedMedia && it !in keptMedia }
            .map { NewMedia(it.assetId, it.role, storedCaption(it.key)) },
        detach = detached.map { it.linkId },
        captions = kept.filter { it.linkId in captions && storedCaption(it.linkId) != it.caption }
            .associate { it.linkId to storedCaption(it.linkId) },
    )
}

private fun EntryForm.storedCaption(key: String): String? = captions[key]?.trim()?.ifEmpty { null }

/**
 * What the form shows: the pictures, videos and reports of the entry, then those just added, with
 * the captions as typed. [assets] are the files of [EntryForm.addedMedia].
 */
internal fun EntryForm.shownMedia(attached: List<LinkedMedia>, assets: List<MediaAssetEntity>): List<GalleryItem> {
    val changes = mediaChanges(attached)
    val assetsById = assets.associateBy { it.id }
    val kept = attached.filter { it.linkId !in changes.detach }
        .map { GalleryItem(it.asset, captions[it.linkId] ?: it.caption, it.role, key = it.linkId) }
    val added = changes.attach.mapNotNull { new ->
        val key = AddedMedia(new.assetId, new.role).key
        assetsById[new.assetId]?.let { GalleryItem(it, captions[key], new.role, key) }
    }
    return kept + added
}
