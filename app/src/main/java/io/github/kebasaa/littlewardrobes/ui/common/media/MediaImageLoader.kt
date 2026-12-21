package io.github.kebasaa.littlewardrobes.ui.common.media

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import java.io.FileNotFoundException
import kotlinx.coroutines.flow.first
import okio.Path.Companion.toOkioPath

/**
 * Coil for this app: takes a [MediaAssetEntity] as the image to load and reads its original from
 * [mediaStore], at the size needed, upright, and from a video a still frame (coil-video registers
 * itself). Loading fails if the file is not on this phone.
 *
 * Scaled images are kept in memory only: there is no second copy of the photos on disk.
 */
fun createMediaImageLoader(context: Context, mediaStore: MediaStore): ImageLoader =
    ImageLoader.Builder(context)
        .components {
            add(Keyer<MediaAssetEntity> { asset, _ -> asset.sha256 })
            add(
                Fetcher.Factory<MediaAssetEntity> { asset, options, _ ->
                    Fetcher {
                        val file = mediaStore.fileOf(asset) ?: throw FileNotFoundException("Not on this phone")
                        SourceFetchResult(
                            source = ImageSource(file.toOkioPath(), options.fileSystem),
                            mimeType = asset.mimeType,
                            dataSource = DataSource.DISK,
                        )
                    }
                },
            )
        }
        .diskCache(null)
        .build()

/** The app's objects, so that the media components need no parameters for them. */
@Composable
internal fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as LittleWardrobesApp).container

/**
 * Goes up by one when the file with [sha256] arrives by a sync while it [isMissing] here (WP-9.4). An image keyed on
 * it loads again then: Coil does not keep a failure.
 */
@Composable
internal fun rememberArrival(sha256: String?, isMissing: Boolean): Int {
    var arrivals by remember(sha256) { mutableIntStateOf(0) }
    val container = appContainer()
    LaunchedEffect(sha256, isMissing) {
        if (sha256 != null && isMissing) {
            container.mediaArrivals.sha256s.first { it == sha256 }
            arrivals++
        }
    }
    return arrivals
}
