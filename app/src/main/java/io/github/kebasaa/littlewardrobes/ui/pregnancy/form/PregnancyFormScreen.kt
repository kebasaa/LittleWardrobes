package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.domain.pregnancy.PREGNANCY_DAYS
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.CountStepper
import io.github.kebasaa.littlewardrobes.ui.pregnancy.OptionalDateField
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancySectionTitle
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import java.time.LocalDate

/**
 * Adds a pregnancy or changes one (PREG-01). Nothing has to be filled in. [onCreated] gets the ID of a
 * new one. [onClose] leads to closing the record, which is never offered more prominently than here.
 * [onEnterBirth] leads to the birth of a baby that was set aside when the others were born.
 */
@Composable
internal fun PregnancyFormScreen(
    onBack: () -> Unit,
    onCreated: (pregnancyId: String) -> Unit,
    onClose: () -> Unit,
    onEnterBirth: () -> Unit,
    viewModel: PregnancyFormViewModel = viewModel(factory = PregnancyFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            is PregnancyFormViewModel.Result.Created -> onCreated(result.pregnancyId)
            PregnancyFormViewModel.Result.Closed -> onBack()
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.pregnancy_form_new else R.string.pregnancy_edit),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            if (viewModel.isNew) {
                Text(
                    text = stringResource(R.string.pregnancy_form_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // After a birth the babies are children: their names and genders are in their own profiles.
            if (viewModel.status != PregnancyStatus.BORN) {
                Babies(form, viewModel.isNew, viewModel.hasSetAside, onEdit = viewModel::edit)
            }
            DueDate(form, rememberToday(), onEdit = viewModel::edit)
            OutlinedTextField(
                value = form.note,
                onValueChange = { note -> viewModel.edit { it.copy(note = note) } },
                label = { Text(stringResource(R.string.pregnancy_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_save))
            }
            if (viewModel.canEnterBirth) {
                TextButton(
                    onClick = onEnterBirth,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.birth_enter_another))
                }
            }
            if (!viewModel.isNew && viewModel.status == PregnancyStatus.ONGOING) {
                TextButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.pregnancy_close))
                }
            }
        }
    }
}

/** The names, the genders and the number of babies. With fewer babies, the parents choose which one is set aside. */
@Composable
private fun Babies(
    form: PregnancyForm,
    isNew: Boolean,
    hasSetAside: Boolean,
    onEdit: ((PregnancyForm) -> PregnancyForm) -> Unit,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    if (isChoosing) {
        SetAsideDialog(
            form = form,
            onChoose = { number ->
                isChoosing = false
                onEdit { it.without(number) }
            },
            onDismiss = { isChoosing = false },
        )
    }
    for (index in form.babies) {
        OutlinedTextField(
            value = form.nameOf(index),
            onValueChange = { name -> onEdit { it.withName(index, name) } },
            label = {
                Text(
                    if (form.babies.size == 1) {
                        stringResource(R.string.pregnancy_name)
                    } else {
                        stringResource(R.string.pregnancy_name_of, index)
                    },
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        GenderChoice(
            title = if (form.babies.size == 1) {
                stringResource(R.string.child_form_gender)
            } else {
                stringResource(R.string.pregnancy_gender_of, index)
            },
            selected = form.genderOf(index),
            onSelect = { gender -> onEdit { it.withGender(index, gender) } },
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(stringResource(R.string.pregnancy_babies), style = MaterialTheme.typography.bodyLarge)
        CountStepper(
            // Minus ends at 1.
            count = form.babies.size - 1,
            onChange = { by ->
                when {
                    by > 0 -> onEdit { it.withOneMore() }
                    // Nothing is recorded for any of them yet.
                    isNew -> onEdit { it.without(it.babies.last()) }
                    else -> isChoosing = true
                }
            },
            lessDescription = stringResource(R.string.pregnancy_babies_less),
            moreDescription = stringResource(R.string.pregnancy_babies_more),
        ) {
            Text(
                text = form.babies.size.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    if (hasSetAside) {
        Text(
            text = stringResource(R.string.pregnancy_babies_kept),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Whether a girl or a boy is expected, if the parents know and want to say so. Can be changed at any time. */
@Composable
private fun GenderChoice(title: String, selected: Gender, onSelect: (Gender) -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
            listOf(
                Gender.GIRL to R.string.child_label_girl,
                Gender.BOY to R.string.child_label_boy,
                Gender.NEUTRAL to R.string.pregnancy_gender_unknown,
            ).forEach { (gender, text) ->
                FilterChip(
                    selected = gender == selected,
                    onClick = { onSelect(gender) },
                    label = { Text(stringResource(text)) },
                )
            }
        }
    }
}

/**
 * Asks which baby is no longer counted, without asking why (PREG-11). A tap on one is the answer; none is
 * suggested.
 */
@Composable
private fun SetAsideDialog(form: PregnancyForm, onChoose: (number: Int) -> Unit, onDismiss: () -> Unit) {
    val resources = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pregnancy_babies_choose)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.pregnancy_babies_kept))
                form.babies.forEach { number ->
                    TextButton(
                        onClick = { onChoose(number) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(babyLabel(resources, form.nameOf(number).trim(), number))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pregnancy_cancel)) }
        },
    )
}

private val DueDateBasis.label: Int
    @StringRes get() = when (this) {
        DueDateBasis.LAST_PERIOD -> R.string.pregnancy_basis_last_period
        DueDateBasis.ULTRASOUND -> R.string.pregnancy_basis_ultrasound
        DueDateBasis.OTHER -> R.string.pregnancy_basis_other
    }

/** How long ago a pregnancy can have been that is recorded afterwards. */
internal const val YEARS_BACK = 30L

/** A little more than a whole pregnancy ahead. */
private const val DAYS_AHEAD = PREGNANCY_DAYS + 20

/**
 * The due date, either as it is or from the first day of the last period. The same date is shown both
 * ways when the parents change what it is based on.
 */
@Composable
private fun DueDate(form: PregnancyForm, today: LocalDate, onEdit: ((PregnancyForm) -> PregnancyForm) -> Unit) {
    PregnancySectionTitle(stringResource(R.string.pregnancy_due_title))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        DueDateBasis.entries.forEach { basis ->
            FilterChip(
                selected = form.basis == basis,
                // Another tap takes it back.
                onClick = { onEdit { it.copy(basis = if (it.basis == basis) null else basis) } },
                label = { Text(stringResource(basis.label)) },
            )
        }
    }
    val fromLastPeriod = form.basis == DueDateBasis.LAST_PERIOD
    val earliest = today.minusYears(YEARS_BACK)
    OptionalDateField(
        label = stringResource(if (fromLastPeriod) R.string.pregnancy_last_period else R.string.pregnancy_due_date),
        date = if (fromLastPeriod) form.lastPeriod else form.dueDate,
        earliest = earliest,
        latest = if (fromLastPeriod) today else today.plusDays(DAYS_AHEAD),
        today = today,
        onChange = { date -> onEdit { if (fromLastPeriod) it.withLastPeriod(date) else it.copy(dueDate = date) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    if (fromLastPeriod && form.dueDate != null) {
        EstimateText(
            estimate = stringResource(R.string.pregnancy_due_calculated, formatDate(form.dueDate)),
            modifier = Modifier
                .padding(horizontal = 32.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
