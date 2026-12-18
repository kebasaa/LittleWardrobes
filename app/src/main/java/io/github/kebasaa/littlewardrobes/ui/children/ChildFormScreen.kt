package io.github.kebasaa.littlewardrobes.ui.children

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Creates or edits a child (CHD-01…CHD-05). [onCreated] gets the ID of a new child. */
@Composable
fun ChildFormScreen(
    onBack: () -> Unit,
    onCreated: (childId: String) -> Unit,
    viewModel: ChildFormViewModel = viewModel(factory = ChildFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            is ChildFormViewModel.Result.Created -> onCreated(result.childId)
            ChildFormViewModel.Result.Closed -> onBack()
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.child_form_title_new else R.string.child_form_title_edit),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val picture by viewModel.picture.collectAsStateWithLifecycle()
        val scroll = rememberScrollState()
        val today = rememberToday()
        var addingPhoto by remember { mutableStateOf(false) }
        // What has to be filled in is at the top; show it if it is missing.
        val requiredMissing = viewModel.showErrors && (!form.isBirthDateValid(today) || form.gender == null)
        LaunchedEffect(requiredMissing) {
            if (requiredMissing) scroll.animateScrollTo(0)
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scroll)
                .padding(bottom = 24.dp),
        ) {
            ChildFormFields(
                form = form,
                picture = picture,
                today = today,
                isNew = viewModel.isNew,
                showErrors = viewModel.showErrors,
                onEdit = viewModel::edit,
                onAddingPhotoChange = { addingPhoto = it },
            )
            Button(
                onClick = viewModel::save,
                enabled = !addingPhoto,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.child_form_save))
            }
            if (!viewModel.isNew) {
                ArchiveButton(onArchive = viewModel::archive, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun ChildFormFields(
    form: ChildForm,
    picture: MediaAssetEntity?,
    today: LocalDate,
    isNew: Boolean,
    showErrors: Boolean,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
    onAddingPhotoChange: (Boolean) -> Unit,
) {
    ChildPhotoSection(
        picture = picture,
        isNew = isNew,
        hasFixedPhoto = form.photoAssetId != null,
        onPhotoChange = { assetId -> onEdit { it.copy(photoAssetId = assetId) } },
        onAddingChange = onAddingPhotoChange,
    )
    OutlinedTextField(
        value = form.name,
        onValueChange = { name -> onEdit { it.copy(name = name) } },
        label = { Text(stringResource(R.string.child_form_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    BirthDateField(
        date = form.birthDate,
        today = today,
        error = when {
            form.birthDate != null && form.birthDate.isAfter(today) -> R.string.child_form_birth_date_future
            form.birthDate == null && showErrors -> R.string.child_form_birth_date_missing
            else -> null
        },
        onChange = { date -> onEdit { it.copy(birthDate = date) } },
    )
    ChoiceGroup(
        title = R.string.child_form_gender,
        options = listOf(
            Gender.GIRL to R.string.child_label_girl,
            Gender.BOY to R.string.child_label_boy,
            Gender.NEUTRAL to R.string.child_form_gender_neutral,
        ),
        selected = form.gender,
        onSelect = { gender -> onEdit { it.copy(gender = gender) } },
        error = R.string.child_form_gender_missing.takeIf { showErrors && form.gender == null },
    )
    if (form.gender == Gender.NEUTRAL) {
        ChoiceGroup(
            title = R.string.child_form_reference,
            options = listOf(
                ReferenceSex.BOTH to R.string.child_form_reference_both,
                ReferenceSex.GIRL to R.string.child_label_girl,
                ReferenceSex.BOY to R.string.child_label_boy,
            ),
            selected = form.referenceSex,
            onSelect = { sex -> onEdit { it.copy(referenceSex = sex) } },
        )
    }

    var expanded by rememberSaveable { mutableStateOf(!isNew) }
    val weightError = showErrors && !form.isBirthWeightValid
    val showMore = expanded || weightError
    TextButton(
        onClick = { expanded = !showMore },
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(if (showMore) R.string.child_form_less else R.string.child_form_more))
        Icon(
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
            modifier = Modifier.rotate(if (showMore) 180f else 0f),
        )
    }
    if (showMore) {
        OutlinedTextField(
            value = form.birthWeight,
            onValueChange = { text ->
                onEdit { it.copy(birthWeight = text.filter { c -> c in '0'..'9' }.take(5)) }
            },
            label = { Text(stringResource(R.string.child_form_birth_weight)) },
            suffix = { Text(stringResource(R.string.child_form_grams)) },
            isError = weightError,
            supportingText = if (weightError) {
                { Text(stringResource(R.string.child_form_birth_weight_invalid)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        ChoiceGroup(
            title = R.string.child_form_sizes,
            options = listOf(
                SizeSystem.EU to R.string.child_form_sizes_eu,
                SizeSystem.AGE to R.string.child_form_sizes_age,
            ),
            selected = form.sizeSystem,
            onSelect = { system -> onEdit { it.copy(sizeSystem = system) } },
        )
        SettingsSwitchRow(
            title = R.string.child_form_four_seasons,
            summary = R.string.child_form_four_seasons_summary,
            checked = form.fourSeasons,
            onCheckedChange = { on -> onEdit { it.copy(fourSeasons = on) } },
        )
    }
}

/** The date of birth as one large button that opens the date picker, with the age below. */
@Composable
private fun BirthDateField(
    date: LocalDate?,
    today: LocalDate,
    @StringRes error: Int?,
    onChange: (LocalDate) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Surface(
            onClick = { picking = true },
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.Transparent,
            border = BorderStroke(1.dp, if (error != null) colors.error else colors.outline),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { role = Role.Button },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.child_form_birth_date),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error != null) colors.error else colors.onSurfaceVariant,
                    )
                    Text(
                        text = date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
                            ?: stringResource(R.string.child_form_birth_date_choose),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_calendar_today),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        val age = date?.let { ageOn(it, today) }
        if (error != null) {
            ErrorText(error, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        } else if (age != null) {
            Text(
                text = ageText(LocalResources.current, age),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
    if (picking) {
        BirthDatePicker(
            initial = date,
            today = today,
            onPick = {
                picking = false
                onChange(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDatePicker(
    initial: LocalDate?,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val pastDates = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = !dateOf(utcTimeMillis).isAfter(today)

            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let(::utcMillisOf),
        initialDisplayedMonthMillis = utcMillisOf(initial ?: today),
        yearRange = minOf(today.year - 30, initial?.year ?: today.year)..maxOf(today.year, initial?.year ?: today.year),
        selectableDates = pastDates,
    )
    val picked = state.selectedDateMillis?.let(::dateOf)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onPick) }, enabled = picked != null) {
                Text(stringResource(R.string.child_form_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.child_form_cancel)) }
        },
    ) {
        // Scrolls where the calendar does not fit: landscape, large fonts.
        DatePicker(state = state, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}

// The date picker counts in milliseconds at midnight UTC.
private const val MILLIS_PER_DAY = 86_400_000L

private fun dateOf(utcMillis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(utcMillis, MILLIS_PER_DAY))

private fun utcMillisOf(date: LocalDate): Long = date.toEpochDay() * MILLIS_PER_DAY

/** One choice out of a few; each whole row is a radio button. */
@Composable
private fun <T> ChoiceGroup(
    @StringRes title: Int,
    options: List<Pair<T, Int>>,
    selected: T?,
    onSelect: (T) -> Unit,
    @StringRes error: Int? = null,
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { heading() },
        )
        if (error != null) ErrorText(error, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.selectableGroup()) {
            options.forEach { (value, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = value == selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .padding(horizontal = 16.dp),
                ) {
                    RadioButton(selected = value == selected, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Read out by TalkBack when it appears. */
@Composable
private fun ErrorText(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ArchiveButton(onArchive: () -> Unit, modifier: Modifier = Modifier) {
    var asking by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { asking = true }, modifier = modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.child_archive))
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.child_archive_title)) },
            text = { Text(stringResource(R.string.child_archive_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onArchive()
                    },
                ) {
                    Text(stringResource(R.string.child_archive_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) { Text(stringResource(R.string.child_form_cancel)) }
            },
        )
    }
}
