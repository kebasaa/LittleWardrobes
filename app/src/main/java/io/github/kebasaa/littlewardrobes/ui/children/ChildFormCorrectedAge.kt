package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.children.MOST_DAYS_EARLY
import io.github.kebasaa.littlewardrobes.domain.children.gestationAtBirth
import io.github.kebasaa.littlewardrobes.domain.children.isBornEarly
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The due date of a child born early and the switch for the corrected age (GRO-07). The parents are not asked
 * twice: with a due date in the pregnancy record, the form only says which one it is. The switch is there only for
 * a child born before 37 weeks.
 *
 * @param pregnancyDueDate the due date of the pregnancy record the child was born from, if it has one.
 */
@Composable
internal fun CorrectedAgeFields(
    form: ChildForm,
    pregnancyDueDate: LocalDate?,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
) {
    val birthDate = form.birthDate ?: return
    val dueDate = pregnancyDueDate ?: form.dueDate
    val colors = MaterialTheme.colorScheme
    if (pregnancyDueDate != null) {
        if (!isBornEarly(birthDate, pregnancyDueDate)) return
        Text(
            text = stringResource(R.string.corrected_age_due_date_from_pregnancy, formatLong(pregnancyDueDate)),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    } else {
        OwnDueDateField(form, birthDate, onEdit)
    }
    val gestation = gestationAtBirth(birthDate, dueDate)
    if (gestation != null && isBornEarly(birthDate, dueDate)) {
        val isOn = form.correctedAge != false
        val summary = if (isOn) {
            stringResource(
                R.string.corrected_age_switch_summary,
                gestationalAgeText(LocalResources.current, gestation, WeekCount.COMPLETED),
            )
        } else {
            stringResource(R.string.corrected_age_switch_summary_off)
        }
        CorrectedAgeSwitch(isOn, summary, onChange = { on -> onEdit { it.copy(correctedAge = on) } })
    }
}

/** The form's own due date, as a button that opens the date picker. */
@Composable
private fun OwnDueDateField(
    form: ChildForm,
    birthDate: LocalDate,
    onEdit: ((ChildForm) -> ChildForm) -> Unit,
) {
    val dueDate = form.dueDate
    // Told at once: the date cannot be saved like this.
    val isWrong = form.isDueDateWrong
    var picking by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Surface(
            onClick = { picking = true },
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.Transparent,
            border = BorderStroke(1.dp, if (isWrong) colors.error else colors.outline),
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
                        text = stringResource(R.string.corrected_age_due_date),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isWrong) colors.error else colors.onSurfaceVariant,
                    )
                    Text(
                        text = dueDate?.let { formatLong(it) } ?: stringResource(R.string.corrected_age_due_date_none),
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
        Text(
            text = stringResource(
                if (isWrong) R.string.corrected_age_due_date_wrong else R.string.corrected_age_due_date_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (isWrong) colors.error else colors.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (dueDate != null) {
            TextButton(
                onClick = { onEdit { it.copy(dueDate = null) } },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.corrected_age_due_date_remove))
            }
        }
    }
    if (picking) {
        BirthDatePicker(
            initial = dueDate,
            today = dueDate ?: birthDate,
            latest = birthDate.plusDays(MOST_DAYS_EARLY.toLong()),
            onPick = { picked ->
                picking = false
                onEdit { it.copy(dueDate = picked) }
            },
            onDismiss = { picking = false },
        )
    }
}

/** A switch with a summary that has a value in it, which `SettingsSwitchRow` cannot show. */
@Composable
private fun CorrectedAgeSwitch(isOn: Boolean, summary: String, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.corrected_age_switch), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        // The row handles the click; the switch only shows the state.
        Switch(checked = isOn, onCheckedChange = null)
    }
}

private fun formatLong(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
