package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Why a record cannot have a date. */
enum class DateProblem { BEFORE_BIRTH, IN_FUTURE }

fun dateProblem(date: LocalDate, birthDate: LocalDate?, today: LocalDate): DateProblem? = when {
    date.isAfter(today) -> DateProblem.IN_FUTURE
    birthDate != null && date.isBefore(birthDate) -> DateProblem.BEFORE_BIRTH
    else -> null
}

/**
 * The date of a record as one large button that opens the date picker, with the child's age on that
 * day below. The picker offers the days from the birth until [today]; any other date, which an
 * earlier entry can have after the date of birth was corrected, is marked as an error.
 */
@Composable
internal fun DateField(
    label: String,
    date: LocalDate,
    birthDate: LocalDate?,
    today: LocalDate,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val problem = dateProblem(date, birthDate, today)
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Surface(
            onClick = { picking = true },
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.Transparent,
            border = BorderStroke(1.dp, if (problem != null) colors.error else colors.outline),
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
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (problem != null) colors.error else colors.onSurfaceVariant,
                    )
                    Text(
                        text = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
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
        val below = when (problem) {
            DateProblem.IN_FUTURE -> stringResource(R.string.growth_date_future)
            DateProblem.BEFORE_BIRTH ->
                stringResource(R.string.growth_date_before_birth, birthDate?.let { formatDate(it) }.orEmpty())
            null -> ageAt(LocalResources.current, birthDate, date)
        }
        if (below != null) {
            Text(
                text = below,
                style = MaterialTheme.typography.bodySmall,
                color = if (problem != null) colors.error else colors.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    if (picking) {
        RecordDatePicker(
            initial = date,
            birthDate = birthDate,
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
private fun RecordDatePicker(
    initial: LocalDate,
    birthDate: LocalDate?,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val firstYear = birthDate?.year ?: (today.year - 30)
    val possibleDates = remember(birthDate, today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                dateProblem(dateOf(utcTimeMillis), birthDate, today) == null

            override fun isSelectableYear(year: Int): Boolean = year in firstYear..today.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMillisOf(initial),
        initialDisplayedMonthMillis = utcMillisOf(initial),
        // Must hold the initial date, even one that is not possible any more.
        yearRange = minOf(firstYear, initial.year)..maxOf(today.year, initial.year),
        selectableDates = possibleDates,
    )
    val picked = state.selectedDateMillis?.let(::dateOf)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onPick) }, enabled = picked != null) {
                Text(stringResource(R.string.growth_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.growth_cancel)) }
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
