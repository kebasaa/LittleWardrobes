package io.github.kebasaa.littlewardrobes.ui.common.media

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.media.isVideo

/**
 * A photo or the still frame of a video, cropped to the size and shape that [modifier] gives:
 *
 * ```
 * MediaThumbnail(picture, contentDescription = null, Modifier.size(48.dp).clip(CircleShape))
 * ```
 *
 * Shows a symbol if [asset] is null or its file is not on this phone (not synced or not restored
 * yet). The original is never changed.
 *
 * @param contentDescription null if the text beside it says the same.
 * @param placeholder the symbol, e.g. `ic_child_placeholder` for a child; by default a picture or
 *   film.
 */
@Composable
fun MediaThumbnail(
    asset: MediaAssetEntity?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    @DrawableRes placeholder: Int? = null,
) {
    var failed by remember(asset?.sha256) { mutableStateOf(false) }
    val arrival = rememberArrival(asset?.sha256, isMissing = failed)
    val description = if (contentDescription == null) {
        Modifier
    } else {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(description),
        contentAlignment = Alignment.Center,
    ) {
        if (asset != null) {
            key(arrival) {
                AsyncImage(
                    model = asset,
                    contentDescription = null,
                    imageLoader = appContainer().mediaImageLoader,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { failed = false },
                    onError = { failed = true },
                    contentScale = contentScale,
                )
            }
        }
        if (asset == null || failed) {
            Icon(
                painter = painterResource(
                    placeholder ?: if (asset?.isVideo == true) R.drawable.ic_media_movie else R.drawable.ic_media_image,
                ),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(SYMBOL_PART),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (asset.isVideo) {
            Icon(
                painter = painterResource(R.drawable.ic_media_play),
                contentDescription = null,
                // Its own background, to be visible on any frame.
                modifier = Modifier
                    .fillMaxHeight(PLAY_PART)
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private const val SYMBOL_PART = 0.5f
private const val PLAY_PART = 0.35f
