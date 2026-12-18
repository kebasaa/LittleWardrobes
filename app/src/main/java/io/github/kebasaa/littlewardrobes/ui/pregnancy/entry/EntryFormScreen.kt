package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.DateField
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyDisclaimer
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import java.time.LocalDate

/**
 * Adds a check-up, an ultrasound, a test or another moment, or changes one. The date, the notes and
 * the pictures come first; the values are folded below (work_plan.md B11). [onRemoved] gets the ID of
 * an entry that was removed here, for the next screen to offer to undo it.
 */
@Composable
internal fun EntryFormScreen(
    onBack: () -> Unit,
    onRemoved: (entryId: String) -> Unit,
    viewModel: EntryFormViewModel = viewModel(factory = EntryFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            EntryFormViewModel.Result.Closed -> onBack()
            is EntryFormViewModel.Result.Removed -> onRemoved(result.entryId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(
            if (viewModel.isNew) R.string.pregnancy_entry_new else R.string.pregnancy_entry_edit,
        ),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val pregnancy = viewModel.pregnancy ?: return@SecondaryScreenScaffold
        val media by viewModel.media.collectAsStateWithLifecycle()
        val today = rememberToday()
        val scroll = rememberScrollState()
        var addingPictures by remember { mutableStateOf(false) }
        var addingReports by remember { mutableStateOf(false) }
        // The date is at the top. A number to check comes into view by itself, see EntryValues.
        val dateIsWrong = dateProblem(form.date, birthDate = null, today = today) != null
        LaunchedEffect(viewModel.failedSaves) {
            if (viewModel.failedSaves > 0 && dateIsWrong) scroll.animateScrollTo(0)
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
            KindChips(form.kind) { kind -> viewModel.edit { it.copy(kind = kind) } }
            EntryDate(form.date, pregnancy, today) { date -> viewModel.edit { it.copy(date = date) } }
            TextEntry(R.string.pregnancy_entry_title, form.title, singleLine = true) { title ->
                viewModel.edit { it.copy(title = title) }
            }
            TextEntry(R.string.pregnancy_entry_notes, form.notes) { notes ->
                viewModel.edit { it.copy(notes = notes) }
            }
            EntryMedia(
                form = form,
                media = media,
                onEdit = viewModel::edit,
                onAddingPicturesChange = { addingPictures = it },
                onAddingReportsChange = { addingReports = it },
            )
            TextEntry(R.string.pregnancy_entry_provider, form.provider, singleLine = true) { provider ->
                viewModel.edit { it.copy(provider = provider) }
            }
            EntryValues(form, pregnancy, viewModel.failedSaves, onEdit = viewModel::edit)
            PregnancyDisclaimer(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Button(
                onClick = viewModel::save,
                enabled = !addingPictures && !addingReports,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_save))
            }
            if (!viewModel.isNew) {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.pregnancy_entry_remove))
                }
            }
        }
    }
}

@Composable
private fun KindChips(selected: PregnancyEntryKind, onSelect: (PregnancyEntryKind) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        PregnancyEntryKind.entries.forEach { kind ->
            FilterChip(
                selected = kind == selected,
                onClick = { onSelect(kind) },
                label = { Text(stringResource(kind.label)) },
            )
        }
    }
}

/** The date, with the gestational age on that day below. */
@Composable
private fun EntryDate(
    date: LocalDate,
    pregnancy: PregnancyProfile,
    today: LocalDate,
    onChange: (LocalDate) -> Unit,
) {
    DateField(
        label = stringResource(R.string.pregnancy_entry_date),
        date = date,
        birthDate = null,
        today = today,
        onChange = onChange,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    val age = gestationalAgeText(pregnancy.pregnancy.dueDate, date)
    if (age != null) EstimateText(age, Modifier.padding(horizontal = 32.dp, vertical = 4.dp))
}

/** The values of the mother and of each baby, folded until they are needed. */
@Composable
private fun EntryValues(
    form: EntryForm,
    pregnancy: PregnancyProfile,
    failedSaves: Int,
    onEdit: ((EntryForm) -> EntryForm) -> Unit,
) {
    val firstToCheck = firstInvalid(form)
    ValueSection(
        title = stringResource(R.string.pregnancy_mother),
        values = PregnancyValue.OF_MOTHER,
        texts = form.mother,
        failedSaves = failedSaves,
        toCheck = firstToCheck.of(baby = null),
        onTextChange = { value, text -> onEdit { it.copy(mother = it.mother + (value to text)) } },
    )
    val resources = LocalResources.current
    // Also a baby that is no longer counted, if it has values here.
    val babies = (1..pregnancy.names.size).toSortedSet().apply { addAll(form.babies.keys) }
    babies.forEach { index ->
        val baby = form.babyOf(index)
        ValueSection(
            title = babyLabel(resources, pregnancy, index),
            values = PregnancyValue.OF_BABY,
            texts = baby.values,
            failedSaves = failedSaves,
            toCheck = firstToCheck.of(baby = index),
            onTextChange = { value, text ->
                onEdit { current ->
                    val now = current.babyOf(index)
                    current.withBaby(index, now.copy(values = now.values + (value to text)))
                }
            },
            isFilled = baby.position.isNotBlank(),
        ) {
            TextEntry(R.string.pregnancy_position, baby.position, singleLine = true) { position ->
                onEdit { current -> current.withBaby(index, current.babyOf(index).copy(position = position)) }
            }
        }
    }
}

/** @param baby its number; null for the mother. */
private data class InvalidValue(val baby: Int?, val value: PregnancyValue)

private fun InvalidValue?.of(baby: Int?): PregnancyValue? = if (this != null && this.baby == baby) value else null

private fun firstInvalid(form: EntryForm): InvalidValue? =
    PregnancyValue.OF_MOTHER.firstOrNull { form.mother.isInvalid(it) }?.let { InvalidValue(null, it) }
        ?: form.babies.toSortedMap().firstNotNullOfOrNull { (index, baby) ->
            PregnancyValue.OF_BABY.firstOrNull { baby.values.isInvalid(it) }?.let { InvalidValue(index, it) }
        }

@Composable
internal fun TextEntry(
    @StringRes label: Int,
    text: String,
    singleLine: Boolean = false,
    onTextChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
