package io.github.kebasaa.littlewardrobes.ui.pregnancy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A date that can be left out, as one large button with the date picker behind it. Unlike
 * `ui/common/DateField` it can be empty, be cleared again and lie in the future.
 *
 * @param earliest the first day that can be chosen, [latest] the last one.
 * @param today the month shown first while there is no [date].
 */
@Composable
internal fun OptionalDateField(
    label: String,
    date: LocalDate?,
    earliest: LocalDate,
    latest: LocalDate,
    today: LocalDate,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { picking = true },
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outline),
            modifier = Modifier
                .weight(1f)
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
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
                            ?: stringResource(R.string.pregnancy_date_choose),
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
        if (date != null) {
            IconButton(onClick = { onChange(null) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_media_close),
                    contentDescription = stringResource(R.string.pregnancy_date_clear),
                )
            }
        }
    }
    if (picking) {
        OptionalDatePicker(
            initial = date,
            earliest = earliest,
            latest = latest,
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
private fun OptionalDatePicker(
    initial: LocalDate?,
    earliest: LocalDate,
    latest: LocalDate,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val possibleDates = remember(earliest, latest) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                dateOf(utcTimeMillis) in earliest..latest

            override fun isSelectableYear(year: Int): Boolean = year in earliest.year..latest.year
        }
    }
    val shown = initial ?: today
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let { utcMillisOf(it) },
        initialDisplayedMonthMillis = utcMillisOf(shown),
        // Must hold the initial date, even one that cannot be chosen any more.
        yearRange = minOf(earliest.year, shown.year)..maxOf(latest.year, shown.year),
        selectableDates = possibleDates,
    )
    val picked = state.selectedDateMillis?.let { dateOf(it) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onPick) }, enabled = picked != null) {
                Text(stringResource(R.string.pregnancy_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pregnancy_cancel)) }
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
