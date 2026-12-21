package io.github.kebasaa.littlewardrobes.ui.common.media

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity

/**
 * The photos and videos of a form until it is saved: those chosen and those taken out. Shared by the forms of a
 * timeline entry and of a milestone; a pregnancy entry has roles and captions as well, and its own version.
 */
interface FormMedia {
    /** IDs of the media assets added since the form was opened. They are attached when it is saved. */
    val addedMedia: List<String>

    /** Keys of the `GalleryItem`s taken out: IDs of links, or of assets in [addedMedia]. */
    val removedMedia: List<String>
}

/** What saving a form does to the photos and videos of its entry. */
data class MediaChanges(
    /** IDs of media assets. */
    val attach: List<String>,
    /** IDs of links. */
    val detach: List<String>,
)

/** @param attached the photos and videos the entry has so far. */
fun FormMedia.mediaChanges(attached: List<LinkedMedia>): MediaChanges {
    val (detached, kept) = attached.partition { it.linkId in removedMedia }
    val keptAssets = kept.map { it.asset.id }
    return MediaChanges(
        // Choosing one again that is there already changes nothing.
        attach = addedMedia.filter { it !in removedMedia && it !in keptAssets },
        detach = detached.map { it.linkId },
    )
}

/** What the form shows: the photos and videos of the entry, then those just added, which are in [added]. */
fun FormMedia.shownMedia(attached: List<LinkedMedia>, added: List<MediaAssetEntity>): List<GalleryItem> {
    val changes = mediaChanges(attached)
    return attached.filter { it.linkId !in changes.detach }.map { it.asGalleryItem() } +
        added.filter { it.id in changes.attach }.map { GalleryItem(it) }
}
