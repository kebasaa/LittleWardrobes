package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.parseNumber
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** What is in the form. The numbers are as typed, with a comma or a point. */
@Serializable
data class MeasurementForm(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val height: String = "",
    val weight: String = "",
    val head: String = "",
    val note: String = "",
    val foot: String = "",
    /** IDs of the media assets added since the form was opened. They are attached when it is saved. */
    val addedPhotos: List<String> = emptyList(),
    /** Keys of the `GalleryItem`s taken out: IDs of links, or of assets in [addedPhotos]. */
    val removedPhotos: List<String> = emptyList(),
) {
    fun textOf(quantity: Quantity): String = when (quantity) {
        Quantity.HEIGHT -> height
        Quantity.WEIGHT -> weight
        Quantity.HEAD -> head
        Quantity.FOOT -> foot
    }

    fun withText(quantity: Quantity, text: String): MeasurementForm = when (quantity) {
        Quantity.HEIGHT -> copy(height = text)
        Quantity.WEIGHT -> copy(weight = text)
        Quantity.HEAD -> copy(head = text)
        Quantity.FOOT -> copy(foot = text)
    }

    /** Something is typed that is no number above 0. */
    fun isInvalid(quantity: Quantity): Boolean = textOf(quantity).isNotBlank() && valueOf(quantity) == null

    private fun valueOf(quantity: Quantity): Double? = parseNumber(textOf(quantity))?.takeIf { it > 0 }

    /** What is in the form now, leaving out what is no number. */
    val details: MeasurementDetails
        get() = MeasurementDetails(
            date = date,
            heightCm = valueOf(Quantity.HEIGHT),
            weightKg = valueOf(Quantity.WEIGHT),
            headCm = valueOf(Quantity.HEAD),
            note = note.trim().ifEmpty { null },
            footCm = valueOf(Quantity.FOOT),
        )

    fun canBeSaved(birthDate: LocalDate?, today: LocalDate): Boolean =
        dateProblem(date, birthDate, today) == null && Quantity.entries.none { isInvalid(it) } && details.hasValue

    fun withPhotos(assetIds: List<String>): MeasurementForm = copy(
        addedPhotos = (addedPhotos + assetIds).distinct(),
        // One that was taken out may be added again.
        removedPhotos = removedPhotos - assetIds.toSet(),
    )

    fun withoutPhoto(key: String): MeasurementForm = copy(removedPhotos = (removedPhotos + key).distinct())
}

fun MeasurementDetails.toForm(): MeasurementForm = MeasurementForm(
    date = date,
    height = heightCm?.let(::formatNumber).orEmpty(),
    weight = weightKg?.let(::formatNumber).orEmpty(),
    head = headCm?.let(::formatNumber).orEmpty(),
    note = note.orEmpty(),
    foot = footCm?.let(::formatNumber).orEmpty(),
)

/** What saving the form does to the photos of the measurement. */
data class PhotoChanges(
    /** IDs of media assets. */
    val attach: List<String>,
    /** IDs of links. */
    val detach: List<String>,
)

/** @param attached the photos the measurement has so far. */
fun MeasurementForm.photoChanges(attached: List<LinkedMedia>): PhotoChanges {
    val (detached, kept) = attached.partition { it.linkId in removedPhotos }
    val keptAssets = kept.map { it.asset.id }
    return PhotoChanges(
        // Choosing a photo again that is there already changes nothing.
        attach = addedPhotos.filter { it !in removedPhotos && it !in keptAssets },
        detach = detached.map { it.linkId },
    )
}

/** The photos the form shows: those of the measurement, then those just added. */
fun MeasurementForm.shownPhotos(attached: List<LinkedMedia>, added: List<MediaAssetEntity>): List<GalleryItem> {
    val changes = photoChanges(attached)
    return attached.filter { it.linkId !in changes.detach }.map { it.asGalleryItem() } +
        added.filter { it.id in changes.attach }.map { GalleryItem(it) }
}
