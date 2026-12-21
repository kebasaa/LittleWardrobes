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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.ChildPregnancySection
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/**
 * Creates or edits a child (CHD-01…CHD-05). For a new one, the name, the date of birth, the gender
 * and the weight and length at birth are asked for at the top and the rest is folded; a date in the
 * future is the due date of a pregnancy instead (CHD-09).
 *
 * @param onCreated gets the new child, or the new pregnancy; also a pregnancy whose birth was undone here.
 * @param onOpen shows the screen of a route, on top of the form.
 */
@Composable
fun ChildFormScreen(
    onBack: () -> Unit,
    onCreated: (ProfileKey) -> Unit,
    onOpen: (route: Any) -> Unit,
    viewModel: ChildFormViewModel = viewModel(factory = ChildFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            is ChildFormViewModel.Result.Created -> onCreated(result.profile)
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
        val pregnancyDueDate by viewModel.pregnancyDueDate.collectAsStateWithLifecycle()
        val scroll = rememberScrollState()
        val today = rememberToday()
        var addingPhoto by remember { mutableStateOf(false) }
        var birthValuesTop by remember { mutableIntStateOf(0) }
        // Show what is missing, which is at the top, or the weight or length that cannot be right.
        LaunchedEffect(viewModel.failedSaves) {
            if (viewModel.failedSaves > 0) scroll.animateScrollTo(if (form.hasRequired(today)) birthValuesTop else 0)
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
                pregnancyDueDate = pregnancyDueDate,
                today = today,
                isNew = viewModel.isNew,
                showErrors = viewModel.failedSaves > 0,
                addingPhoto = addingPhoto,
                onEdit = viewModel::edit,
                onAddingPhotoChange = { addingPhoto = it },
                onBirthValuesPlaced = { top -> birthValuesTop = top },
            )
            Button(
                onClick = { viewModel.save(today) },
                enabled = !addingPhoto,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.child_form_save))
            }
            val childId = viewModel.childId
            if (childId != null) {
                ChildPregnancySection(
                    childId = childId,
                    onOpen = onOpen,
                    onBirthUndone = { id ->
                        if (id == null) onBack() else onCreated(ProfileKey(ProfileKind.PREGNANCY, id))
                    },
                )
                ArchiveButton(onArchive = viewModel::archive, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun ChildFormFields(
    form: ChildForm,
    picture: MediaAssetEntity?,
    pregnancyDueDate: LocalDate?,
    today: LocalDate,
    isNew: Boolean,
    showErrors: Boolean,
    addingPhoto: Boolean,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
    onAddingPhotoChange: (Boolean) -> Unit,
    onBirthValuesPlaced: (top: Int) -> Unit,
) {
    val isDueDate = isNew && form.isInFuture(today)
    var expanded by rememberSaveable { mutableStateOf(false) }

    if (!isNew) PhotoField(form, picture, onEdit, onAddingPhotoChange)
    NameField(form.name, onEdit)
    BirthDateField(form, today, isNew, showErrors, onEdit)
    ChoiceGroup(
        title = R.string.child_form_gender,
        options = listOf(
            Gender.GIRL to R.string.child_label_girl,
            Gender.BOY to R.string.child_label_boy,
            Gender.NEUTRAL to
                if (isDueDate) R.string.pregnancy_gender_unknown else R.string.child_form_gender_neutral,
        ),
        selected = form.gender,
        onSelect = { gender -> onEdit { it.copy(gender = gender) } },
        // Before the birth it may not be known.
        error = R.string.child_form_gender_missing.takeIf { showErrors && !isDueDate && form.gender == null },
    )
    if (!isDueDate) {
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
        BirthValueFields(
            values = form.birth,
            onEdit = { change -> onEdit { it.copy(birth = change(it.birth)) } },
            showErrors = showErrors,
            modifier = Modifier.onGloballyPositioned { onBirthValuesPlaced(it.positionInParent().y.roundToInt()) },
            hint = if (isNew) stringResource(R.string.child_form_birth_values_later) else null,
        )
        CorrectedAgeFields(form, pregnancyDueDate, onEdit)
    }

    val showMore = !isDueDate && (!isNew || expanded)
    if (isNew) {
        if (!isDueDate) MoreButton(expanded, onClick = { expanded = !expanded })
        // Not folded while a photo is being added: the form would never get it.
        if (showMore || addingPhoto) PhotoField(form, picture, onEdit, onAddingPhotoChange)
        if (isDueDate && form.hasMoreThanAPregnancy) {
            Text(
                text = stringResource(R.string.child_form_due_date_not_saved),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    if (showMore) {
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

@Composable
private fun PhotoField(
    form: ChildForm,
    picture: MediaAssetEntity?,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
    onAddingChange: (Boolean) -> Unit,
) {
    ChildPhotoSection(
        picture = picture,
        gender = form.gender,
        hasPhoto = form.photoAssetId != null,
        onPhotoChange = { assetId -> onEdit { it.copy(photoAssetId = assetId) } },
        onAddingChange = onAddingChange,
    )
}

@Composable
private fun NameField(name: String, onEdit: ((ChildForm) -> ChildForm) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = { new -> onEdit { it.copy(name = new) } },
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
}

/** Shows what is folded, or folds it again. */
@Composable
private fun MoreButton(expanded: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(
            text = stringResource(if (expanded) R.string.child_form_less else R.string.child_form_more),
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
            modifier = Modifier.rotate(if (expanded) 180f else 0f),
        )
    }
}

/**
 * The date of birth as one large button that opens the date picker, with the age below. For a new
 * child a date in the future is the due date, and the field says so.
 */
@Composable
private fun BirthDateField(
    form: ChildForm,
    today: LocalDate,
    isNew: Boolean,
    showErrors: Boolean,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
) {
    val date = form.birthDate
    val isDueDate = isNew && form.isInFuture(today)
    val error = when {
        !isNew && form.isInFuture(today) -> R.string.child_form_birth_date_future
        date == null && showErrors -> R.string.child_form_birth_date_missing
        else -> null
    }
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
                        text = stringResource(
                            if (isDueDate) R.string.child_form_due_date else R.string.child_form_birth_date,
                        ),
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
        val below = when {
            error != null -> stringResource(error)
            isDueDate -> stringResource(R.string.child_form_due_date_notice)
            date != null -> ageOn(date, today)?.let { ageText(LocalResources.current, it) }
            isNew -> stringResource(R.string.child_form_birth_date_expected)
            else -> null
        }
        if (below != null) DateNote(below, if (error != null) colors.error else colors.onSurfaceVariant)
        if (isDueDate && form.isTooFarAhead(today)) {
            DateNote(stringResource(R.string.child_form_due_date_check), colors.tertiary)
        }
    }
    if (picking) {
        BirthDatePicker(
            initial = date,
            today = today,
            latest = latestDate(isNew, today),
            onPick = { picked ->
                picking = false
                onEdit { it.copy(birthDate = picked) }
            },
            onDismiss = { picking = false },
        )
    }
}

/** A line below the date, read out by TalkBack when it changes. */
@Composable
private fun DateNote(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * The last day the date picker offers. A new child can still be expected; far enough ahead that a
 * wrong year is asked about and not just impossible to choose. A child who has a profile is born.
 */
internal fun latestDate(isNew: Boolean, today: LocalDate): LocalDate = if (isNew) today.plusYears(2) else today

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthDatePicker(
    initial: LocalDate?,
    today: LocalDate,
    latest: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val possibleDates = remember(latest) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = !dateOf(utcTimeMillis).isAfter(latest)

            override fun isSelectableYear(year: Int): Boolean = year <= latest.year
        }
    }
    val shown = initial ?: today
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let(::utcMillisOf),
        initialDisplayedMonthMillis = utcMillisOf(shown),
        // Must hold the initial date, even one that cannot be chosen any more.
        yearRange = minOf(today.year - 30, shown.year)..maxOf(latest.year, shown.year),
        selectableDates = possibleDates,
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
