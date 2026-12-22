package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ExpectedBaby
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.domain.children.gestationAtBirth
import io.github.kebasaa.littlewardrobes.ui.children.BirthValueFields
import io.github.kebasaa.littlewardrobes.ui.children.ageText
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.pregnancy.OptionalDateField
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import java.time.LocalDate
import kotlin.math.roundToInt

/** How long ago a birth can have been that is entered afterwards. */
private const val YEARS_BACK = 30L

/**
 * "The baby is born" (PREG-07): the date of birth and, if the parents want to, the name, the gender, the
 * weight and the length, one part for each baby. Only the date is needed.
 *
 * Each of several babies has a switch, so that nobody has to enter all of them. The texts neither ask why
 * nor congratulate (PREG-11).
 *
 * @param onBorn gets the child whose profile to show now.
 */
@Composable
internal fun BirthFormScreen(
    onBack: () -> Unit,
    onBorn: (childId: String) -> Unit,
    viewModel: BirthFormViewModel = viewModel(factory = BirthFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            is BirthFormViewModel.Result.Born -> onBorn(result.childId)
            BirthFormViewModel.Result.Closed -> onBack()
            null -> Unit
        }
    }

    SecondaryScreenScaffold(title = stringResource(R.string.birth_title), onBack = onBack) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val pregnancy = viewModel.pregnancy ?: return@SecondaryScreenScaffold
        val resources = LocalResources.current
        val today = rememberToday()
        val scroll = rememberScrollState()
        val tops = remember { mutableStateMapOf<Int, Int>() }
        // To the first baby for which something is missing or cannot be right.
        LaunchedEffect(viewModel.failedSaves) {
            val top = form.firstIncomplete(today)?.let { tops[it] }
            if (viewModel.failedSaves > 0 && top != null) scroll.animateScrollTo(top)
        }
        val areSeveral = form.babies.size > 1

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scroll)
                .padding(bottom = 24.dp),
        ) {
            Hint(stringResource(if (areSeveral) R.string.birth_hint_several else R.string.birth_hint))
            form.babies.forEachIndexed { position, baby ->
                val expected = pregnancy.unborn.first { it.number == baby.number }
                Column(
                    Modifier.onGloballyPositioned { tops[baby.number] = it.positionInParent().y.roundToInt() },
                ) {
                    if (position > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    BabyHeading(
                        label = babyLabel(resources, pregnancy, baby.number),
                        baby = expected,
                        isIncluded = baby.isIncluded,
                        onIncludedChange = if (areSeveral) {
                            { isOn -> viewModel.edit(baby.number) { it.copy(isIncluded = isOn) } }
                        } else {
                            null
                        },
                    )
                    if (baby.isIncluded) {
                        BabyFields(
                            baby = baby,
                            dueDate = pregnancy.pregnancy.dueDate,
                            today = today,
                            showErrors = viewModel.failedSaves > 0,
                            onEdit = { change -> viewModel.edit(baby.number, change) },
                        )
                    } else {
                        Hint(stringResource(R.string.birth_set_aside), isAnnounced = true)
                    }
                }
            }
            val canSave = form.included.isNotEmpty()
            Button(
                onClick = { viewModel.save(today) },
                enabled = canSave,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_save))
            }
            if (!canSave) Hint(stringResource(R.string.birth_none), isAnnounced = true)
        }
    }
}

@Composable
private fun Hint(text: String, isAnnounced: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(if (isAnnounced) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
    )
}

/**
 * Whose birth it is: the profile as the parents know it, with its photo.
 *
 * @param onIncludedChange null for the only baby, which has no switch.
 */
@Composable
private fun BabyHeading(
    label: String,
    baby: ExpectedBaby,
    isIncluded: Boolean,
    onIncludedChange: ((Boolean) -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onIncludedChange == null) {
                    Modifier
                } else {
                    Modifier.toggleable(value = isIncluded, role = Role.Switch, onValueChange = onIncludedChange)
                },
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ChildAvatar(baby.photo, baby.gender, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (onIncludedChange != null) {
            Spacer(Modifier.width(16.dp))
            // The row handles the click; the switch only shows the state.
            Switch(checked = isIncluded, onCheckedChange = null)
        }
    }
}

@Composable
private fun BabyFields(
    baby: BabyBirthForm,
    dueDate: LocalDate?,
    today: LocalDate,
    showErrors: Boolean,
    onEdit: ((BabyBirthForm) -> BabyBirthForm) -> Unit,
) {
    BirthDate(baby, today, showErrors, onEdit)
    val birthDate = baby.birthDate
    if (birthDate != null && dueDate != null && gestationAtBirth(birthDate, dueDate) == null) {
        Hint(stringResource(R.string.birth_far_from_due_date), isAnnounced = true)
    }
    OutlinedTextField(
        value = baby.name,
        onValueChange = { name -> onEdit { it.copy(name = name) } },
        label = { Text(stringResource(R.string.pregnancy_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    Text(
        text = stringResource(R.string.child_form_gender),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics { heading() },
    )
    Column(Modifier.selectableGroup()) {
        listOf(
            Gender.GIRL to R.string.child_label_girl,
            Gender.BOY to R.string.child_label_boy,
            Gender.NEUTRAL to R.string.child_form_gender_neutral,
        ).forEach { (gender, text) ->
            ChoiceRow(
                text = stringResource(text),
                isSelected = baby.gender == gender,
                onSelect = { onEdit { it.copy(gender = gender) } },
            )
        }
    }
    BirthValueFields(
        values = baby.values,
        onEdit = { change -> onEdit { it.copy(values = change(it.values)) } },
        showErrors = showErrors,
        hint = stringResource(R.string.child_form_birth_values_later),
    )
}

/** The date starts empty: a date the app suggested could be saved without being looked at. */
@Composable
private fun BirthDate(
    baby: BabyBirthForm,
    today: LocalDate,
    showErrors: Boolean,
    onEdit: ((BabyBirthForm) -> BabyBirthForm) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OptionalDateField(
            label = stringResource(R.string.child_form_birth_date),
            date = baby.birthDate,
            earliest = today.minusYears(YEARS_BACK),
            latest = today,
            today = today,
            onChange = { date -> onEdit { it.copy(birthDate = date) } },
        )
        val isMissing = showErrors && !baby.hasDate(today)
        val below = if (isMissing) {
            stringResource(R.string.child_form_birth_date_missing)
        } else {
            baby.birthDate?.let { ageOn(it, today) }?.let { ageText(LocalResources.current, it) }
        }
        if (below != null) {
            Text(
                text = below,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.run { if (isMissing) error else onSurfaceVariant },
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
