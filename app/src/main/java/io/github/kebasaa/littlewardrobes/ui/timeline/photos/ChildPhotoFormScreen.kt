package io.github.kebasaa.littlewardrobes.ui.timeline.photos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventDate
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventFormFrame
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventFormViewModel
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventMedia
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.measuredText

/**
 * Adds photos of a child or changes an entry of them (TL-05). [onRemoved] gets the ID of an entry that
 * was removed here, for the next screen to offer to undo it.
 */
@Composable
fun ChildPhotoFormScreen(
    onBack: () -> Unit,
    onRemoved: (eventId: String) -> Unit,
    onOpenReminder: () -> Unit,
    viewModel: EventFormViewModel = viewModel(factory = EventFormViewModel.PhotoFactory),
) {
    val media by viewModel.media.collectAsStateWithLifecycle()
    val measurements by viewModel.measurementsOfDay.collectAsStateWithLifecycle()
    EventFormFrame(
        viewModel = viewModel,
        title = stringResource(if (viewModel.isNew) R.string.photos_form_new else R.string.photos_form_edit),
        removeLabel = stringResource(R.string.photos_remove),
        onBack = onBack,
        onRemoved = onRemoved,
        below = {
            TextButton(
                onClick = onOpenReminder,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.photos_reminder_open))
            }
        },
    ) { form, onAddingChange ->
        EventMedia(form, viewModel, allowVideo = false, onAddingChange = onAddingChange)
        if (viewModel.failedSaves > 0 && media.isEmpty()) {
            Text(
                text = stringResource(R.string.photos_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (form.isOfSeveralDays) {
            val today = rememberToday()
            SeveralDays(onUseOneDate = { viewModel.edit { it.copy(chosenDate = it.date(today)) } })
        } else {
            EventDate(form, viewModel)
        }
        OutlinedTextField(
            value = form.description,
            onValueChange = { text -> viewModel.edit { it.copy(description = text) } },
            label = { Text(stringResource(R.string.photos_caption)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        measurements.forEach { measurement ->
            val isLinked = measurement.id == form.measurementId
            MeasurementRow(
                measurement = measurement,
                isLinked = isLinked,
                onChange = { viewModel.edit { it.copy(measurementId = if (isLinked) null else measurement.id) } },
            )
        }
    }
}

/** In place of the date, see `EventForm.isOfSeveralDays`. */
@Composable
private fun SeveralDays(onUseOneDate: () -> Unit) {
    Text(
        text = stringResource(R.string.photos_several_days),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    TextButton(
        onClick = onUseOneDate,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.photos_one_date))
    }
}

/** What was measured on the day of the photo. The whole row is the checkbox. */
@Composable
private fun MeasurementRow(measurement: MeasurementEntity, isLinked: Boolean, onChange: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isLinked, role = Role.Checkbox, onValueChange = { onChange() })
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Checkbox(checked = isLinked, onCheckedChange = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.photos_measurement), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = measuredText(measurement, isSpoken = false),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
