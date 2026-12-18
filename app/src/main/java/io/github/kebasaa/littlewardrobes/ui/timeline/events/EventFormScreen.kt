package io.github.kebasaa.littlewardrobes.ui.timeline.events

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.DateField
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton

/**
 * Adds another event, e.g. the first day at nursery, or changes one (TL-04). [onRemoved] gets the ID of
 * an event that was removed here, for the next screen to offer to undo it.
 */
@Composable
fun EventFormScreen(
    onBack: () -> Unit,
    onRemoved: (eventId: String) -> Unit,
    viewModel: EventFormViewModel = viewModel(factory = EventFormViewModel.EventFactory),
) {
    EventFormFrame(
        viewModel = viewModel,
        title = stringResource(if (viewModel.isNew) R.string.events_form_new else R.string.events_form_edit),
        removeLabel = stringResource(R.string.events_remove),
        onBack = onBack,
        onRemoved = onRemoved,
    ) { form, onAddingChange ->
        val isMissing = viewModel.failedSaves > 0 && form.title.isBlank()
        OutlinedTextField(
            value = form.title,
            onValueChange = { title -> viewModel.edit { it.copy(title = title) } },
            label = { Text(stringResource(R.string.events_title)) },
            isError = isMissing,
            supportingText = {
                Text(
                    text = stringResource(if (isMissing) R.string.events_title_missing else R.string.events_title_hint),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        EventDate(form, viewModel)
        OutlinedTextField(
            value = form.description,
            onValueChange = { text -> viewModel.edit { it.copy(description = text) } },
            label = { Text(stringResource(R.string.events_description)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        EventMedia(form, viewModel, allowVideo = true, onAddingChange = onAddingChange)
    }
}

/**
 * What the forms of photos and other events have in common: the frame, saving and removing.
 *
 * @param below for a new entry, under the button that saves it.
 * @param fields gets what is in the form, and what to tell while files are being added.
 */
@Composable
internal fun EventFormFrame(
    viewModel: EventFormViewModel,
    title: String,
    removeLabel: String,
    onBack: () -> Unit,
    onRemoved: (eventId: String) -> Unit,
    below: @Composable ColumnScope.() -> Unit = {},
    fields: @Composable ColumnScope.(form: EventForm, onAddingChange: (Boolean) -> Unit) -> Unit,
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            EventFormViewModel.Result.Closed -> onBack()
            is EventFormViewModel.Result.Removed -> onRemoved(result.eventId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(title = title, onBack = onBack) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val childHint by viewModel.childHint.collectAsStateWithLifecycle()
        val scroll = rememberScrollState()
        var isAddingMedia by remember { mutableStateOf(false) }
        // What has to be filled in is at the top; show it if it is missing.
        LaunchedEffect(viewModel.failedSaves) {
            if (viewModel.failedSaves > 0) scroll.animateScrollTo(0)
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scroll)
                .padding(vertical = 8.dp),
        ) {
            ChildHintText(childHint)
            fields(form) { isAddingMedia = it }
            Button(
                onClick = viewModel::save,
                enabled = !isAddingMedia,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.growth_save))
            }
            if (viewModel.isNew) {
                below()
            } else {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(removeLabel)
                }
            }
        }
    }
}

@Composable
internal fun EventDate(form: EventForm, viewModel: EventFormViewModel) {
    val today = rememberToday()
    DateField(
        label = stringResource(R.string.growth_date),
        date = form.date(today),
        birthDate = viewModel.child?.birthDate,
        today = today,
        onChange = { date -> viewModel.edit { it.copy(chosenDate = date) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** The photos and videos of the entry, and what adds more. */
@Composable
internal fun EventMedia(
    form: EventForm,
    viewModel: EventFormViewModel,
    allowVideo: Boolean,
    onAddingChange: (Boolean) -> Unit,
) {
    val media by viewModel.media.collectAsStateWithLifecycle()
    MediaGallery(
        items = media,
        modifier = Modifier.padding(top = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        onRemove = { item -> viewModel.edit { it.withoutMedia(item.key) } },
    )
    val removed = form.removedMedia.size
    if (removed > 0) {
        TextButton(
            onClick = { viewModel.edit { it.withEarlierMedia() } },
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .heightIn(min = 48.dp),
        ) {
            Text(pluralStringResource(R.plurals.events_media_back, removed, removed))
        }
    }
    MediaPickerButton(
        onAdded = viewModel::addMedia,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        allowVideo = allowVideo,
        onImportingChange = onAddingChange,
    )
}
