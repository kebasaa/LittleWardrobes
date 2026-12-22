package io.github.kebasaa.littlewardrobes.ui.timeline.photos

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.SeriesPhoto
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventRepository
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.ProfilePictureMenu
import io.github.kebasaa.littlewardrobes.ui.common.media.ZoomableMedia
import io.github.kebasaa.littlewardrobes.ui.common.media.positionText
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.measuredText
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @param photos oldest first. */
data class PhotoSeriesState(val birthDate: LocalDate?, val photos: List<SeriesPhoto>)

class ChildPhotosViewModel(
    childId: String,
    children: ChildRepository,
    private val events: TimelineEventRepository,
) : ViewModel() {
    /** Null until it has been read. */
    val state: StateFlow<PhotoSeriesState?> =
        combine(children.child(childId), events.photoSeries(childId)) { child, photos ->
            PhotoSeriesState(child?.birthDate, photos)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun undoRemoval(id: String) = launchChange { events.restore(id) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ChildPhotosViewModel(childId, container.children, container.timelineEvents)
            }
        }
    }
}

/**
 * The photo series of a child (TL-06): one photo at a time on the whole screen, in the order they were
 * taken, each with its date and the child's age.
 *
 * @param eventId the entry whose first photo is shown first; null: the newest photo.
 * @param removal what the form of a photo has removed.
 */
@Composable
fun ChildPhotosScreen(
    childId: String,
    eventId: String?,
    onEdit: (eventId: String) -> Unit,
    onOpenReminder: () -> Unit,
    onBack: () -> Unit,
    removal: Removal,
    viewModel: ChildPhotosViewModel = viewModel(factory = ChildPhotosViewModel.factory(childId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize()) {
        val state = current ?: return@Surface
        val messages = remember { SnackbarHostState() }
        UndoRemoval(
            removal = removal,
            message = stringResource(R.string.timeline_removed),
            onUndo = viewModel::undoRemoval,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                if (state.photos.isEmpty()) {
                    NoPhotos(onBack)
                } else {
                    PhotoSeries(state, eventId, onEdit, onOpenReminder, onBack, messages)
                }
            }
            SnackbarHost(
                hostState = messages,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(bottom = 80.dp),
            )
        }
    }
}

/** After the last photo was removed. */
@Composable
private fun NoPhotos(onBack: () -> Unit) {
    SymbolButton(R.drawable.ic_arrow_back, R.string.navigate_back, onClick = onBack)
    Text(
        text = stringResource(R.string.photos_none),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
    )
}

@Composable
private fun PhotoSeries(
    state: PhotoSeriesState,
    eventId: String?,
    onEdit: (eventId: String) -> Unit,
    onOpenReminder: () -> Unit,
    onBack: () -> Unit,
    messages: SnackbarHostState,
) {
    val photos = state.photos
    val firstShown = photos.indexOfFirst { it.eventId == eventId }.let { if (it < 0) photos.lastIndex else it }
    val pager = rememberPagerState(initialPage = firstShown) { photos.size }
    val scope = rememberCoroutineScope()
    // The pager moves back by itself after the last one was removed, but only with its next layout.
    val index = pager.currentPage.coerceIn(photos.indices)
    val photo = photos[index]

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SymbolButton(R.drawable.ic_arrow_back, R.string.navigate_back, onClick = onBack)
            Text(
                text = positionText(GalleryItem(photo.asset), index, photos.size),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            // A phone with viewing only adds no photos, so it has no reminder of them either.
            if (LocalCanChange.current) {
                SymbolButton(R.drawable.ic_notifications, R.string.photos_reminder_open, onClick = onOpenReminder)
                SymbolButton(R.drawable.ic_edit, R.string.photos_form_edit, onClick = { onEdit(photo.eventId) })
            }
            ProfilePictureMenu(GalleryItem(photo.asset, linkId = photo.linkId), messages)
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            // The neighbours are ready when they are swiped in; all others are not loaded.
            beyondViewportPageCount = 1,
            // Stays with its photo if one is added or removed before it.
            key = { page -> photos.getOrNull(page)?.linkId ?: page },
        ) { page ->
            val shown = photos.getOrNull(page)
            if (shown != null) {
                val item = GalleryItem(shown.asset, linkId = shown.linkId)
                ZoomableMedia(item, description = positionText(item, page, photos.size))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            SymbolButton(
                icon = R.drawable.ic_chevron_left,
                label = R.string.photos_previous,
                isEnabled = index > 0,
                onClick = { scope.launch { pager.animateScrollToPage(index - 1) } },
            )
            PhotoText(photo, state.birthDate, Modifier.weight(1f))
            SymbolButton(
                icon = R.drawable.ic_chevron_right,
                label = R.string.photos_next,
                isEnabled = index < photos.lastIndex,
                onClick = { scope.launch { pager.animateScrollToPage(index + 1) } },
            )
        }
    }
}

/** When it was, what was measured on that day and the caption. TalkBack reads it out for each photo. */
@Composable
private fun PhotoText(photo: SeriesPhoto, birthDate: LocalDate?, modifier: Modifier) {
    Box(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        // Each starts at the top of its text.
        key(photo.linkId) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    // A long caption leaves most of the screen to the photo.
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = dateAndAge(photo.date, birthDate),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                if (photo.measurement != null) {
                    Text(
                        text = measuredText(photo.measurement, isSpoken = false),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (!photo.caption.isNullOrBlank()) {
                    Text(
                        text = photo.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SymbolButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = isEnabled) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}
