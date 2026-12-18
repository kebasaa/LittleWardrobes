package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementEntry
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.NoteText
import java.time.LocalDate

private const val VALUE_SEPARATOR = " · "

/** One measurement of the history: what was measured, when, the note and the photos (GRO-03). */
@Composable
internal fun MeasurementRow(entry: MeasurementEntry, birthDate: LocalDate?, onClick: () -> Unit) {
    val details = entry.measurement.details
    val values = Quantity.entries.mapNotNull { quantity -> quantity.of(details)?.let { quantity to it } }
    val shown = values.map { (quantity, value) ->
        val text = valueText(quantity, value)
        // The unit tells height and weight apart, but not height and head circumference.
        if (quantity == Quantity.HEAD) stringResource(R.string.growth_head_short, text) else text
    }
    val spoken = values.map { (quantity, value) ->
        stringResource(R.string.growth_value_description, stringResource(quantity.label), valueText(quantity, value))
    }
    Column(Modifier.fillMaxWidth()) {
        HistoryRow(
            headline = if (shown.isEmpty()) stringResource(R.string.growth_no_value) else shown.joinToString(VALUE_SEPARATOR),
            spokenHeadline = if (spoken.isEmpty()) stringResource(R.string.growth_no_value) else spoken.joinToString(", "),
            detail = dateAndAge(details.date, birthDate),
            note = details.note,
            onClickLabel = stringResource(R.string.growth_open),
            onClick = onClick,
        )
        MediaGallery(
            items = entry.media.map { it.asGalleryItem() },
            modifier = Modifier.padding(bottom = 12.dp),
            thumbnailSize = 64.dp,
            contentPadding = PaddingValues(horizontal = 16.dp),
        )
    }
}

/**
 * The birth weight as the first entry of the history (GRO-01). It is no measurement but belongs to
 * the profile, which [onClick] opens.
 */
@Composable
internal fun BirthWeightRow(birthWeightG: Int, birthDate: LocalDate, onClick: () -> Unit) {
    val weight = valueText(Quantity.WEIGHT, birthWeightG / 1000.0)
    HistoryRow(
        headline = weight,
        spokenHeadline = stringResource(
            R.string.growth_value_description,
            stringResource(R.string.growth_birth_weight),
            weight,
        ),
        detail = stringResource(
            R.string.growth_date_age,
            formatDate(birthDate),
            stringResource(R.string.growth_birth_weight),
        ),
        note = null,
        onClickLabel = stringResource(R.string.growth_open_profile),
        onClick = onClick,
    )
}

/**
 * A row of a history: the value in front, below it when it was. Shared with the clothing sizes.
 *
 * @param spokenHeadline what TalkBack reads for [headline].
 * @param source where the value comes from, if that is not plain.
 * @param onClick null if there is nothing to open.
 */
@Composable
internal fun HistoryRow(
    headline: String,
    detail: String,
    modifier: Modifier = Modifier,
    spokenHeadline: String = headline,
    source: String? = null,
    note: String? = null,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val shownNote = note?.takeIf { it.isNotBlank() }
    val description = listOfNotNull(spokenHeadline, detail, source, shownNote).joinToString(", ")
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick))
            // One label for the whole row.
            .semantics(mergeDescendants = true) { contentDescription = description }
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(headline, style = MaterialTheme.typography.titleMedium)
        listOfNotNull(detail, source).forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (shownNote != null) NoteText(shownNote, Modifier.padding(top = 4.dp))
    }
}
