package io.github.kebasaa.littlewardrobes.ui.common.media

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.media.isVideo
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange

/**
 * [items] one at a time on the whole screen, uncropped: swipe to the next, pinch or double-tap to
 * zoom in, e.g. to read a photographed report. Videos are played by [VideoPlayer]. A saved photo can be
 * made the profile picture ([ProfilePictureMenu]). A phone with viewing only offers neither that nor "Remove".
 */
@Composable
fun MediaViewer(
    items: List<GalleryItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onRemove: ((GalleryItem) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pager = rememberPagerState(initialPage = initialIndex.coerceIn(items.indices)) { items.size }
        // The pager moves back by itself after the last one was removed, but only with its next layout.
        val index = pager.currentPage.coerceIn(items.indices)
        val item = items[index]
        val messages = remember { SnackbarHostState() }

        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.ic_media_close), stringResource(R.string.media_close))
                    }
                    Text(
                        text = positionText(item, index, items.size),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (onRemove != null && LocalCanChange.current) {
                        IconButton(onClick = { onRemove(item) }) {
                            Icon(painterResource(R.drawable.ic_media_delete), stringResource(R.string.media_remove))
                        }
                    }
                    ProfilePictureMenu(item, messages)
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    key = { page -> items.getOrNull(page)?.key ?: page },
                ) { page ->
                    val shown = items.getOrNull(page)
                    if (shown != null) {
                        val description = describe(shown, page, items.size)
                        if (shown.asset.isVideo) {
                            VideoPlayer(shown.asset, description, isCurrent = pager.settledPage == page)
                        } else {
                            ZoomableMedia(shown, description)
                        }
                    }
                }
                val caption = item.caption
                if (!caption.isNullOrBlank()) BottomText(caption)
            }
            SnackbarHost(
                hostState = messages,
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .wrapContentHeight(Alignment.Bottom),
            )
        }
    }
}

@Composable
internal fun BottomText(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** A photo, uncropped. Pinch or double-tap to zoom in. */
@Composable
internal fun ZoomableMedia(item: GalleryItem, description: String) {
    val context = LocalContext.current
    var area by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var failed by remember { mutableStateOf(false) }
    val arrival = rememberArrival(item.asset.sha256, isMissing = failed)

    fun zoomTo(newZoom: Float, newOffset: Offset) {
        zoom = newZoom.coerceIn(1f, MAX_ZOOM)
        // No further than the edges of the enlarged area.
        val limitX = area.width * (zoom - 1f) / 2f
        val limitY = area.height * (zoom - 1f) / 2f
        offset = Offset(newOffset.x.coerceIn(-limitX, limitX), newOffset.y.coerceIn(-limitY, limitY))
    }
    val gestures = rememberTransformableState { _, zoomChange, panChange, _ ->
        zoomTo(zoom * zoomChange, offset + panChange)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { area = it }
            // With one finger and not enlarged, the pager gets the gesture.
            .transformable(gestures, canPan = { zoom > 1f })
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { zoomTo(if (zoom > 1f) 1f else DOUBLE_TAP_ZOOM, Offset.Zero) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (area.width > 0 && area.height > 0) {
            // Loaded with twice the screen's resolution, so that it stays sharp when enlarged; the
            // whole original could need more memory than the phone has.
            val request = remember(context, item.asset, area) {
                ImageRequest.Builder(context)
                    .data(item.asset)
                    .size(area.width * RESOLUTION, area.height * RESOLUTION)
                    .build()
            }
            // Loads again when a sync brings the file.
            key(arrival) {
                AsyncImage(
                    model = request,
                    contentDescription = description,
                    imageLoader = appContainer().mediaImageLoader,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offset.x
                            translationY = offset.y
                        },
                    onSuccess = { failed = false },
                    onError = { failed = true },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        if (failed) BottomText(stringResource(R.string.media_not_here))
    }
}

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val RESOLUTION = 2
