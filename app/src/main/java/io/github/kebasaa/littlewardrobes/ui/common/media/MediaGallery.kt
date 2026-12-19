package io.github.kebasaa.littlewardrobes.ui.common.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.media.isVideo

/** One entry of a [MediaGallery]: attached already ([asGalleryItem]) or, in a form, only imported. */
data class GalleryItem(
    val asset: MediaAssetEntity,
    val caption: String? = null,
    val role: MediaRole = MediaRole.PICTURE,
    /** Where it is attached to its record; null if it was only imported in a form. */
    val linkId: String? = null,
    /** Of several with the same one, the first is shown. */
    val key: String = linkId ?: asset.id,
)

fun LinkedMedia.asGalleryItem(): GalleryItem = GalleryItem(asset, caption, role, linkId)

/**
 * The photos, videos and reports of a record in a row; a tap opens one full-screen, where the
 * others follow by swiping. Draws nothing if [items] is empty.
 *
 * @param onRemove if given, the full-screen view offers "Remove". Detaching keeps the file for 30
 *   days (`MediaStore.detach`, `attachAgain`), so it needs no confirmation but an undo.
 */
@Composable
fun MediaGallery(
    items: List<GalleryItem>,
    modifier: Modifier = Modifier,
    thumbnailSize: Dp = 96.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onRemove: ((GalleryItem) -> Unit)? = null,
) {
    // In a form, the same photo can be added twice.
    val shown = remember(items) { items.distinctBy { it.key } }
    var openIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(shown.isEmpty()) {
        // After the last one was removed; else the next one added would open by itself.
        if (shown.isEmpty()) openIndex = null
    }
    if (shown.isEmpty()) return

    LazyRow(
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(shown, key = { _, item -> item.key }) { index, item ->
            Box(
                modifier = Modifier
                    .size(thumbnailSize)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        onClickLabel = stringResource(R.string.media_open),
                        role = Role.Button,
                        onClick = { openIndex = index },
                    ),
            ) {
                MediaThumbnail(
                    asset = item.asset,
                    contentDescription = describe(item, index, shown.size),
                    modifier = Modifier.size(thumbnailSize),
                )
                if (item.role == MediaRole.REPORT) {
                    Icon(
                        painter = painterResource(R.drawable.ic_media_report),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small)
                            .padding(2.dp)
                            .size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    val index = openIndex
    if (index != null) {
        MediaViewer(
            items = shown,
            initialIndex = index,
            onDismiss = { openIndex = null },
            onRemove = onRemove,
        )
    }
}

/** "Picture 2 of 5", after the caption if there is one. */
@Composable
internal fun describe(item: GalleryItem, index: Int, count: Int): String {
    val position = positionText(item, index, count)
    val caption = item.caption
    return if (caption.isNullOrBlank()) {
        position
    } else {
        stringResource(R.string.media_caption_position, caption, position)
    }
}

@Composable
internal fun positionText(item: GalleryItem, index: Int, count: Int): String = stringResource(
    when {
        item.role == MediaRole.REPORT -> R.string.media_report_position
        item.asset.isVideo -> R.string.media_video_position
        else -> R.string.media_picture_position
    },
    index + 1,
    count,
)
