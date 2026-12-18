package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.DateField
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.numberCharacters
import kotlinx.coroutines.delay

/**
 * Adds a measurement or changes one, with its photos (GRO-02, GRO-03). [onRemoved] gets the ID of a
 * measurement that was removed here, for the next screen to offer to undo it.
 */
@Composable
fun MeasurementFormScreen(
    onBack: () -> Unit,
    onRemoved: (measurementId: String) -> Unit,
    viewModel: MeasurementFormViewModel = viewModel(factory = MeasurementFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            MeasurementFormViewModel.Result.Closed -> onBack()
            is MeasurementFormViewModel.Result.Removed -> onRemoved(result.measurementId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.growth_form_new else R.string.growth_form_edit),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val photos by viewModel.photos.collectAsStateWithLifecycle()
        val scroll = rememberScrollState()
        val today = rememberToday()
        var addingPhotos by remember { mutableStateOf(false) }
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
            DateField(
                label = stringResource(R.string.growth_date),
                date = form.date,
                birthDate = viewModel.child?.birthDate,
                today = today,
                onChange = { date -> viewModel.edit { it.copy(date = date) } },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            MeasuredValues(
                form = form,
                doubts = viewModel.doubts(),
                showErrors = viewModel.failedSaves > 0,
                onEdit = viewModel::edit,
            )
            OutlinedTextField(
                value = form.note,
                onValueChange = { note -> viewModel.edit { it.copy(note = note) } },
                label = { Text(stringResource(R.string.growth_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            MeasurementPhotos(
                form = form,
                photos = photos,
                onEdit = viewModel::edit,
                onAddingChange = { addingPhotos = it },
            )
            Button(
                onClick = viewModel::save,
                enabled = !addingPhotos,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.growth_save))
            }
            if (!viewModel.isNew) {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.growth_remove_measurement))
                }
            }
        }
    }
}

@Composable
private fun MeasuredValues(
    form: MeasurementForm,
    doubts: Map<Quantity, Doubt>,
    showErrors: Boolean,
    onEdit: ((MeasurementForm) -> MeasurementForm) -> Unit,
) {
    val nothingEntered = showErrors && Quantity.entries.all { form.textOf(it).isBlank() }
    Text(
        text = stringResource(if (nothingEntered) R.string.growth_values_missing else R.string.growth_values_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = if (nothingEntered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Quantity.entries.forEach { quantity ->
        NumberField(
            quantity = quantity,
            text = form.textOf(quantity),
            onTextChange = { text -> onEdit { it.withText(quantity, text) } },
            isInvalid = showErrors && form.isInvalid(quantity),
            doubt = doubts[quantity]?.let { doubtText(quantity, form, it) },
        )
    }
}

/** How long the parents have stopped typing before a [NumberField] asks about the number. */
private const val TYPING_PAUSE_MILLIS = 700L

/** @param doubt a question about the number, which does not stop the parents from saving. */
@Composable
private fun NumberField(
    quantity: Quantity,
    text: String,
    onTextChange: (String) -> Unit,
    isInvalid: Boolean,
    doubt: String?,
) {
    // The first digit of a number would nearly always be a reason to ask.
    var settledText by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        if (settledText != text) {
            delay(TYPING_PAUSE_MILLIS)
            settledText = text
        }
    }
    val below = when {
        isInvalid -> stringResource(R.string.growth_number_invalid, formatNumber(68.5))
        settledText == text -> doubt
        else -> null
    }
    OutlinedTextField(
        value = text,
        onValueChange = { onTextChange(numberCharacters(it)) },
        label = { Text(stringResource(quantity.label)) },
        suffix = { Text(stringResource(quantity.unit)) },
        isError = isInvalid,
        supportingText = if (below == null) {
            null
        } else {
            {
                Text(
                    text = below,
                    color = if (isInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** Asks whether the number was typed correctly. Never a judgement about the child. */
@Composable
private fun doubtText(quantity: Quantity, form: MeasurementForm, doubt: Doubt): String {
    val value = valueText(quantity, quantity.of(form.details) ?: 0.0)
    return when (doubt) {
        Doubt.OutOfRange -> stringResource(R.string.growth_check_value, value)
        is Doubt.LessThan -> stringResource(
            R.string.growth_check_less,
            value,
            valueText(quantity, doubt.other.value),
            formatDate(doubt.other.date),
        )
        is Doubt.MoreThan -> stringResource(
            R.string.growth_check_more,
            value,
            valueText(quantity, doubt.other.value),
            formatDate(doubt.other.date),
        )
    }
}

@Composable
private fun MeasurementPhotos(
    form: MeasurementForm,
    photos: List<GalleryItem>,
    onEdit: ((MeasurementForm) -> MeasurementForm) -> Unit,
    onAddingChange: (Boolean) -> Unit,
) {
    MediaGallery(
        items = photos,
        modifier = Modifier.padding(top = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        onRemove = { item -> onEdit { it.withoutPhoto(item.key) } },
    )
    val removed = form.removedPhotos.size
    if (removed > 0) {
        TextButton(
            onClick = { onEdit { it.copy(removedPhotos = emptyList()) } },
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .heightIn(min = 48.dp),
        ) {
            Text(pluralStringResource(R.plurals.growth_pictures_back, removed, removed))
        }
    }
    MediaPickerButton(
        onAdded = { added -> onEdit { form -> form.withPhotos(added.map { it.id }) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        allowVideo = false,
        onImportingChange = onAddingChange,
    )
}
