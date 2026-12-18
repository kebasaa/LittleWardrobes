package io.github.kebasaa.littlewardrobes.ui.common.media

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import coil3.compose.AsyncImage
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import java.io.File

/**
 * A video on a page of the full-screen viewer. Its still frame is shown until the parents tap "Play";
 * only then is there a player, one at most. It is gone again when the page is left or the app is in the
 * background.
 *
 * After turning the phone it goes on where it was. After the background it waits, paused.
 *
 * @param isCurrent whether its page is the one on the screen.
 */
@Composable
internal fun VideoPlayer(asset: MediaAssetEntity, description: String, isCurrent: Boolean) {
    val store = appContainer().mediaStore
    var isOpen by rememberSaveable(asset.id) { mutableStateOf(false) }
    var file by remember(asset.id) { mutableStateOf<File?>(null) }
    var isMissing by remember(asset.id) { mutableStateOf(false) }
    LaunchedEffect(isCurrent) {
        if (!isCurrent) isOpen = false
    }
    LaunchedEffect(isOpen, asset.id) {
        if (isOpen) {
            file = store.fileOf(asset)
            isMissing = file == null
        }
    }

    val playable = file
    if (isOpen && playable != null) {
        OpenVideo(asset, playable, description)
    } else {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                StillFrame(asset, description)
                FilledIconButton(onClick = { isOpen = true }, modifier = Modifier.size(72.dp)) {
                    Symbol(R.drawable.ic_media_play, R.string.media_play, Modifier.size(48.dp))
                }
            }
            if (isMissing) BottomText(stringResource(R.string.media_not_here))
        }
    }
}

/** Also there until the first frame of the player, so that nothing flickers. */
@Composable
private fun StillFrame(asset: MediaAssetEntity, description: String?) {
    AsyncImage(
        model = asset,
        contentDescription = description,
        imageLoader = appContainer().mediaImageLoader,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Fit,
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun OpenVideo(asset: MediaAssetEntity, file: File, description: String) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var position by rememberSaveable { mutableLongStateOf(0L) }
    var playsOnStart by rememberSaveable { mutableStateOf(true) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    LifecycleStartEffect(file) {
        val created = createPlayer(context)
        created.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)), position)
        created.playWhenReady = playsOnStart
        created.prepare()
        player = created
        onStopOrDispose {
            position = created.currentPosition
            playsOnStart = created.playWhenReady && activity?.isChangingConfigurations == true
            player = null
            created.release()
        }
    }
    val error = rememberErrorState(player).error

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            // A texture moves with its page, a surface would not.
            ContentFrame(
                player = player,
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                shutter = { StillFrame(asset, description = null) },
            )
        }
        if (error == null) VideoControls(player) else BottomText(stringResource(R.string.media_video_error))
    }
}

/** It stops the music of another app while it plays, and pauses when the headphones are pulled out. */
@OptIn(UnstableApi::class)
private fun createPlayer(context: Context): ExoPlayer {
    val audio = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    return ExoPlayer.Builder(context)
        .setAudioAttributes(audio, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()
}

private const val PROGRESS_INTERVAL_MILLIS = 200L

@OptIn(UnstableApi::class)
@Composable
private fun VideoControls(player: ExoPlayer?) {
    val button = rememberPlayPauseButtonState(player)
    val progress = rememberProgressStateWithTickInterval(player, PROGRESS_INTERVAL_MILLIS)
    val duration = progress.durationMs.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
    val position = progress.currentPositionMs.coerceIn(0L, duration)
    // Where the finger is on the slider; the video goes there once it is lifted.
    var chosen by remember { mutableStateOf<Float?>(null) }
    val shown = chosen?.toLong() ?: position

    // A video is watched without touching the screen.
    val view = LocalView.current
    val isPlaying = button.isEnabled && !button.showPlay
    DisposableEffect(view, isPlaying) {
        view.keepScreenOn = isPlaying
        onDispose { view.keepScreenOn = false }
    }

    val positionLabel = stringResource(R.string.media_video_slider)
    val spokenPosition = stringResource(R.string.media_video_time_spoken, timeText(shown), timeText(duration))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        IconButton(onClick = button::onClick, enabled = button.isEnabled) {
            if (button.showPlay) {
                Symbol(R.drawable.ic_media_play, R.string.media_play)
            } else {
                Symbol(R.drawable.ic_media_pause, R.string.media_pause)
            }
        }
        Slider(
            value = shown.toFloat(),
            onValueChange = { chosen = it },
            onValueChangeFinished = {
                chosen?.let { player?.seekTo(it.toLong()) }
                chosen = null
            },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = duration > 0,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .semantics {
                    contentDescription = positionLabel
                    stateDescription = spokenPosition
                },
        )
    }
    Text(
        text = stringResource(R.string.media_video_time, timeText(shown), timeText(duration)),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** "01:05" */
private fun timeText(millis: Long): String = DateUtils.formatElapsedTime(millis / 1_000)

@Composable
private fun Symbol(@DrawableRes icon: Int, @StringRes label: Int, modifier: Modifier = Modifier) {
    Icon(painterResource(icon), contentDescription = stringResource(label), modifier = modifier)
}
