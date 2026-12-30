package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementEntry
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.NoteText
import io.github.kebasaa.littlewardrobes.ui.common.estimateText
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaGallery
import io.github.kebasaa.littlewardrobes.ui.common.media.asGalleryItem
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndCorrectedAge
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.valueText
import java.time.LocalDate

/**
 * The value selected in the chart, in large type: when it was measured, its percentile as an estimate, and the arrows
 * to the values before and after it. In the main chart it is the height and the weight of that day. A tap opens the
 * form it was entered in, on a phone that may change things.
 *
 * @param entry the measurement it belongs to; null for the birth weight and length.
 */
@Composable
internal fun SelectedValue(
    chart: PlottedChart,
    dot: GrowthDot,
    entry: MeasurementEntry?,
    birthDate: LocalDate?,
    onSelect: (GrowthDot) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    basis: AgeBasis? = null,
) {
    val values = when (chart) {
        is GrowthChart -> listOf(chart.request.quantity to dot.value)
        is WeightForHeightChart -> listOfNotNull(
            dot.heightCm?.let { Quantity.HEIGHT to it },
            Quantity.WEIGHT to dot.value,
        )
    }
    val shown = values.map { (quantity, value) -> valueText(quantity, value) to formatNumber(value) }
    val date = if (entry == null) {
        stringResource(R.string.growth_date_age, formatDate(dot.date), stringResource(R.string.growth_at_birth))
    } else if (dot.corrected && basis != null) {
        dateAndCorrectedAge(dot.date, basis)
    } else {
        dateAndAge(dot.date, birthDate)
    }
    val percentiles = percentilesText(LocalResources.current, chart.percentiles[dot.key].orEmpty())
    val noCurve = stringResource(withoutPercentile(chart, dot))
    val note = entry?.measurement?.note?.takeIf { it.isNotBlank() }
    val named = values.map { (quantity, value) ->
        stringResource(R.string.growth_value_description, stringResource(quantity.label), valueText(quantity, value))
    }
    val comparison = if (percentiles == null) noCurve else estimateText(percentiles)
    val description = (named + listOfNotNull(date, comparison, note)).joinToString(", ")
    val canOpen = LocalCanChange.current
    val open = if (canOpen) {
        Modifier.clickable(
            onClickLabel = stringResource(
                if (entry == null) R.string.growth_chart_open_profile else R.string.growth_chart_open,
            ),
            role = Role.Button,
            onClick = onOpen,
        )
    } else {
        Modifier
    }
    val index = chart.dots.indexOfFirst { it.key == dot.key }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier
                .weight(1f)
                // Not clipped to rounded corners: the text begins at the edge, and they would cut its last line.
                .then(open)
                // One label for all of it, read out when another value is selected.
                .clearAndSetSemantics {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    // Two values are a little smaller, so that they have room beside the arrows.
                    text = largeValue(shown, unitSize = if (shown.size > 1) 20.sp else 24.sp),
                    style = if (shown.size > 1) {
                        MaterialTheme.typography.headlineLarge
                    } else {
                        MaterialTheme.typography.displaySmall
                    },
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (canOpen) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(20.dp),
                    )
                }
            }
            Text(text = date, style = MaterialTheme.typography.bodyMedium)
            if (percentiles == null) {
                Text(
                    text = noCurve,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                EstimateText(percentiles)
            }
        }
        StepButton(
            icon = R.drawable.ic_chevron_left,
            description = R.string.growth_chart_earlier,
            target = chart.dots.getOrNull(index - 1),
            onSelect = onSelect,
        )
        StepButton(
            icon = R.drawable.ic_chevron_right,
            description = R.string.growth_chart_later,
            target = chart.dots.getOrNull(index + 1),
            onSelect = onSelect,
        )
    }
}

/** The note and the photos of the selected measurement (GRO-03), below the chart. */
@Composable
internal fun SelectedDetails(entry: MeasurementEntry, modifier: Modifier = Modifier) {
    val note = entry.measurement.note?.takeIf { it.isNotBlank() }
    Column(modifier) {
        if (note != null) NoteText(note, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        MediaGallery(
            items = entry.media.map { it.asGalleryItem() },
            modifier = Modifier.padding(vertical = 4.dp),
            thumbnailSize = 64.dp,
            contentPadding = PaddingValues(horizontal = 16.dp),
        )
    }
}

/** Why there is no percentile. */
@StringRes
private fun withoutPercentile(chart: PlottedChart, dot: GrowthDot): Int = when (chart) {
    is GrowthChart -> chart.request.quantity.withoutCurves ?: R.string.growth_chart_no_curve
    is WeightForHeightChart ->
        if (dot.isBeforeDueDate) R.string.growth_main_before_due_date else R.string.growth_main_no_curve
}

/** Each of the [values] with its number, which is large; the unit is smaller. */
private fun largeValue(values: List<Pair<String, String>>, unitSize: TextUnit): AnnotatedString = buildAnnotatedString {
    val small = SpanStyle(fontSize = unitSize, fontWeight = FontWeight.Medium)
    values.forEachIndexed { index, (value, number) ->
        if (index > 0) withStyle(small) { append(" · ") }
        val offset = length
        append(value)
        val start = value.indexOf(number)
        if (start > 0) addStyle(small, offset, offset + start)
        val end = start + number.length
        if (start >= 0 && end < value.length) addStyle(small, offset + end, offset + value.length)
    }
}

/** To the value before or after; without a [target] there is none. */
@Composable
private fun StepButton(
    @DrawableRes icon: Int,
    @StringRes description: Int,
    target: GrowthDot?,
    onSelect: (GrowthDot) -> Unit,
) {
    FilledIconButton(
        onClick = { target?.let(onSelect) },
        enabled = target != null,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier
            .padding(start = 4.dp)
            .size(48.dp),
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(description))
    }
}
