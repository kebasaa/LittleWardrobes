package io.github.kebasaa.littlewardrobes.ui.milestones.record

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.DateField
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton
import java.time.LocalDate

/** What WP-4.3 compares with the reference ages: a built-in milestone and when the child reached it. */
data class MilestoneToCompare(
    val child: ChildEntity,
    /** Known to the `MilestoneCatalogue`. */
    val milestoneKey: String,
    /** As in the form now, so it changes while the parents edit it. */
    val achieved: Achieved,
)

/**
 * Records a milestone or opens a record, with its photos and videos (MS-02). There is no separate
 * screen to look at a record. [onRemoved] gets the ID of a record that was removed here, for the
 * next screen to offer to undo it.
 *
 * @param comparison the place for the reference ages of WP-4.3, below the date. Only for built-in
 *   milestones, and only while the form has a possible date or age.
 */
@Composable
internal fun MilestoneFormScreen(
    onBack: () -> Unit,
    onRemoved: (recordId: String) -> Unit,
    comparison: @Composable (MilestoneToCompare) -> Unit = {},
    viewModel: MilestoneFormViewModel = viewModel(factory = MilestoneFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            MilestoneFormViewModel.Result.Closed -> onBack()
            is MilestoneFormViewModel.Result.Removed -> onRemoved(result.recordId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.milestones_form_new else R.string.milestones_form_edit),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val (child, type) = viewModel.subject ?: return@SecondaryScreenScaffold
        val media by viewModel.media.collectAsStateWithLifecycle()
        val recordedMeanwhile by viewModel.recordedMeanwhile.collectAsStateWithLifecycle()
        val resources = LocalResources.current
        val scroll = rememberScrollState()
        val today = rememberToday()
        var addingMedia by remember { mutableStateOf(false) }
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
            MilestoneTitle(type)
            val other = recordedMeanwhile
            // Not while saving: the new record itself is there before the form closes.
            if (other != null && !viewModel.isSaving) {
                Text(
                    text = stringResource(
                        R.string.milestones_recorded_meanwhile,
                        achievedText(resources, other.achieved, child.birthDate),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            WhenReached(
                form = form,
                birthDate = child.birthDate,
                today = today,
                showErrors = viewModel.failedSaves > 0,
                onEdit = viewModel::edit,
            )
            val milestone = type.builtIn
            val achieved = form.achieved
            if (milestone != null && achieved != null && form.canBeSaved(child.birthDate, today)) {
                comparison(MilestoneToCompare(child, milestone.key, achieved))
            }
            OutlinedTextField(
                value = form.note,
                onValueChange = { note -> viewModel.edit { it.copy(note = note) } },
                label = { Text(stringResource(R.string.milestones_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            RecordMedia(
                form = form,
                media = media,
                onEdit = viewModel::edit,
                onAddingChange = { addingMedia = it },
            )
            Button(
                onClick = viewModel::save,
                enabled = !addingMedia,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.milestones_save))
            }
            if (!viewModel.isNew) {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.milestones_remove))
                }
            }
        }
    }
}

/** The name, and what is meant by it. */
@Composable
private fun MilestoneTitle(type: MilestoneType) {
    val texts = rememberMilestoneTexts()
    val description = texts.descriptionOf(type)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = texts.nameOf(type),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Either the day or the approximate age (B3): the choice shows only the fields for one of them. */
@Composable
private fun WhenReached(
    form: MilestoneForm,
    birthDate: LocalDate?,
    today: LocalDate,
    showErrors: Boolean,
    onEdit: ((MilestoneForm) -> MilestoneForm) -> Unit,
) {
    Column(
        Modifier
            .padding(top = 8.dp)
            .selectableGroup(),
    ) {
        ChoiceRow(R.string.milestones_on_date, isSelected = !form.isAge) { onEdit { it.copy(isAge = false) } }
        ChoiceRow(R.string.milestones_at_age, isSelected = form.isAge) { onEdit { it.copy(isAge = true) } }
    }
    if (form.isAge) {
        AgeFields(
            form = form,
            error = form.ageProblem(birthDate, today).takeIf { showErrors },
            onEdit = onEdit,
        )
    } else {
        DateField(
            label = stringResource(R.string.milestones_date),
            date = form.date,
            birthDate = birthDate,
            today = today,
            onChange = { date -> onEdit { it.copy(date = date) } },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** One of several that exclude each other; the whole row is the radio button. */
@Composable
internal fun ChoiceRow(@StringRes label: Int, isSelected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp),
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The age in months, or a range, and below it in words what will be saved. */
@Composable
private fun AgeFields(
    form: MilestoneForm,
    error: AgeProblem?,
    onEdit: ((MilestoneForm) -> MilestoneForm) -> Unit,
) {
    val achieved = form.achieved as? Achieved.AtAge
    val below = when (error) {
        AgeProblem.MISSING -> stringResource(R.string.milestones_age_missing)
        AgeProblem.SECOND_IS_SMALLER -> stringResource(R.string.milestones_age_smaller)
        AgeProblem.IN_FUTURE -> stringResource(R.string.milestones_age_future)
        null -> if (achieved == null) stringResource(R.string.milestones_age_hint) else ageInWords(achieved)
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        MonthField(
            label = R.string.milestones_age_from,
            text = form.ageFrom,
            isError = error == AgeProblem.MISSING || error == AgeProblem.IN_FUTURE,
            imeAction = ImeAction.Next,
            onChange = { text -> onEdit { it.copy(ageFrom = text) } },
        )
        MonthField(
            label = R.string.milestones_age_to,
            text = form.ageTo,
            isError = error == AgeProblem.SECOND_IS_SMALLER,
            imeAction = ImeAction.Done,
            onChange = { text -> onEdit { it.copy(ageTo = text) } },
        )
        Text(
            text = below,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** "At about 40 months (3 years, 4 months)": months are hard to count for an older child. */
@Composable
private fun ageInWords(age: Achieved.AtAge): String {
    val resources = LocalResources.current
    val text = achievedText(resources, age, birthDate = null)
    val inYears = listOfNotNull(age.fromMonths, age.toMonths).mapNotNull { yearsAndMonths(resources, it) }
    return if (inYears.isEmpty()) {
        text
    } else {
        stringResource(R.string.milestones_age_in_years, text, inYears.joinToString(" – "))
    }
}

@Composable
private fun MonthField(
    @StringRes label: Int,
    text: String,
    isError: Boolean,
    imeAction: ImeAction,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = text,
        onValueChange = { onChange(monthCharacters(it)) },
        label = { Text(stringResource(label)) },
        suffix = { Text(stringResource(R.string.milestones_unit_months)) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun RecordMedia(
    form: MilestoneForm,
    media: List<GalleryItem>,
    onEdit: ((MilestoneForm) -> MilestoneForm) -> Unit,
    onAddingChange: (Boolean) -> Unit,
) {
    MediaGallery(
        items = media,
        modifier = Modifier.padding(top = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        onRemove = { item -> onEdit { it.withoutMedia(item.key) } },
    )
    val removed = form.removedMedia.size
    if (removed > 0) {
        TextButton(
            onClick = { onEdit { it.copy(removedMedia = emptyList()) } },
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .heightIn(min = 48.dp),
        ) {
            Text(pluralStringResource(R.plurals.milestones_media_back, removed, removed))
        }
    }
    MediaPickerButton(
        onAdded = { added -> onEdit { form -> form.withMedia(added.map { it.id }) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        onImportingChange = onAddingChange,
    )
}
