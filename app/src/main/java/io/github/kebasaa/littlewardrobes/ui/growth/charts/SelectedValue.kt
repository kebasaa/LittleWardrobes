package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementEntry
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.NoteText
import io.github.kebasaa.littlewardrobes.ui.common.estimateText
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndCorrectedAge
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.valueText
import java.time.LocalDate

/**
 * The value selected in the chart: when it was measured, its percentile as an estimate, the note
 * and the photos (GRO-03), and the way to the form.
 *
 * @param entry the measurement it belongs to; null for the birth weight and length.
 */
@Composable
internal fun SelectedValue(
    chart: GrowthChart,
    dot: GrowthDot,
    entry: MeasurementEntry?,
    birthDate: LocalDate?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    basis: AgeBasis? = null,
) {
    val quantity = chart.request.indicator.quantity
    val value = valueText(quantity, dot.value)
    val date = if (entry == null) {
        stringResource(R.string.growth_date_age, formatDate(dot.date), stringResource(R.string.growth_at_birth))
    } else if (dot.corrected && basis != null) {
        dateAndCorrectedAge(dot.date, basis)
    } else {
        dateAndAge(dot.date, birthDate)
    }
    val percentiles = percentilesText(LocalResources.current, chart.percentiles[dot.key].orEmpty())
    val noCurve = stringResource(R.string.growth_chart_no_curve)
    val note = entry?.measurement?.note?.takeIf { it.isNotBlank() }
    val description = listOfNotNull(
        stringResource(R.string.growth_value_description, stringResource(quantity.label), value),
        date,
        if (percentiles == null) noCurve else estimateText(percentiles),
        note,
    ).joinToString(", ")

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .weight(1f)
                        // One label for all of it, read out when another value is selected.
                        .clearAndSetSemantics {
                            contentDescription = description
                            liveRegion = LiveRegionMode.Polite
                        }
                        .padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Text(value, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = date,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (percentiles == null) {
                        Text(
                            text = noCurve,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        EstimateText(percentiles)
                    }
                    if (note != null) NoteText(note, Modifier.padding(top = 4.dp))
                }
                // The form, which a phone with viewing only does not open.
                if (LocalCanChange.current) {
                    IconButton(onClick = onOpen, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(
                                if (entry == null) R.string.growth_chart_open_profile else R.string.growth_chart_open,
                            ),
                        )
                    }
                }
            }
            // The photos of one value have nothing to do with those of the next.
            key(dot.key) {
                MediaGallery(
                    items = entry?.media.orEmpty().map { it.asGalleryItem() },
                    modifier = Modifier.padding(bottom = 12.dp),
                    thumbnailSize = 64.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                )
            }
        }
    }
}
