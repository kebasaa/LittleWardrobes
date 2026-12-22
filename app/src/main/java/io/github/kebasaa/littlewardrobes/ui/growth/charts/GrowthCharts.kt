package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.growthSexes
import io.github.kebasaa.littlewardrobes.ui.children.ChildFormRoute
import io.github.kebasaa.littlewardrobes.ui.common.ComparisonDisclaimer
import io.github.kebasaa.littlewardrobes.ui.common.CorrectedAgeNote
import io.github.kebasaa.littlewardrobes.ui.growth.GrowthState
import io.github.kebasaa.littlewardrobes.ui.growth.MeasurementFormRoute
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.report.GrowthReportButton
import io.github.kebasaa.littlewardrobes.ui.growth.report.hasValues
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Calculates the charts, off the main thread. */
class GrowthChartsViewModel(private val reference: Deferred<GrowthReference>) : ViewModel() {
    private val latest = mutableMapOf<GrowthIndicator, GrowthChart>()

    /** The chart if it was the last one calculated, e.g. when it is scrolled into view again. */
    internal fun latest(request: ChartRequest): GrowthChart? =
        latest[request.indicator]?.takeIf { it.request == request }

    /** Call it on the main thread. */
    internal suspend fun chart(request: ChartRequest): GrowthChart =
        latest(request)
            ?: withContext(Dispatchers.Default) { reference.await().chart(request) }
                .also { latest[request.indicator] = it }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                GrowthChartsViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.growthReference)
            }
        }
    }
}

/**
 * The child's height and weight over the WHO's growth curves (GRO-04, GRO-05), joined by a line. There is one
 * chart at a time: a swipe to the side leads to the other one. Below it is one of the values with its
 * percentile: the latest until another is tapped. If no value is on a curve, it says why; it shows nothing as long
 * as nothing was measured.
 *
 * @param onOpen shows the screen of a route.
 */
@Composable
fun GrowthCharts(
    state: GrowthState,
    onOpen: (route: Any) -> Unit,
    viewModel: GrowthChartsViewModel = viewModel(factory = GrowthChartsViewModel.Factory),
) {
    val child = state.child
    val basis = state.ageBasis
    val dots = remember(child, state.measurements, basis) {
        val measurements = state.measurements.map { it.measurement }
        GrowthIndicator.entries
            .associateWith { growthDots(child, measurements, it, basis) }
            .filterValues { it.isNotEmpty() }
    }
    if (dots.isEmpty()) {
        ValuesWithoutCurves(state)
        return
    }

    // Null: what fits the child's values best.
    var chosenRange by rememberSaveable { mutableStateOf<AgeRange?>(null) }
    var chosenDot by rememberSaveable { mutableStateOf<String?>(null) }

    val indicators = dots.keys.toList()
    val pager = rememberPagerState { indicators.size }
    val scope = rememberCoroutineScope()
    // The pager notices only with its next layout that there is a chart less.
    val page = pager.targetPage.coerceIn(indicators.indices)
    // From the height and the weight, so that the ages stay when switching between them.
    val range = chosenRange ?: AgeRange.reaching(dots.values.maxOf { it.last().ageDays })
    val sexes = growthSexes(child.gender, child.referenceSex)
    // All of them, so that the next one is there when the parents swipe.
    val charts = indicators.map { indicator ->
        key(indicator) {
            viewModel.chartOf(ChartRequest(indicator, sexes, range, dots.getValue(indicator)))
        }
    }
    fun selectedIn(chart: GrowthChart): GrowthDot? =
        chart.dots.find { it.key == chosenDot } ?: chart.dots.lastOrNull()

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        // With large text the ages go to a second row.
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IndicatorSwitch(
                indicators = indicators,
                selected = indicators[page],
                onChange = { scope.launch { pager.animateScrollToPage(indicators.indexOf(it)) } },
            )
            RangeMenu(range, onChange = { chosenRange = it })
        }
        HorizontalPager(
            state = pager,
            // Asked for a chart that has just gone, too: the pager learns of it only afterwards.
            key = { index -> indicators.getOrNull(index)?.name ?: index },
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
        ) { index ->
            val indicator = indicators.getOrNull(index)
            if (indicator != null) {
                val chart = charts[index]
                ChartPage(
                    indicator = indicator,
                    sexes = sexes,
                    chart = chart,
                    selected = chart?.let { selectedIn(it) },
                    onSelect = { chosenDot = it.key },
                )
            }
        }
        val chart = charts[page]
        val selected = chart?.let { selectedIn(it) }
        if (chart != null && selected != null) {
            val entry = state.measurements.find { it.measurement.id == selected.measurementId }
            // Not for a measurement that was just removed, until there is a chart without it.
            if (entry != null || selected.measurementId == null) {
                SelectedValue(
                    chart = chart,
                    dot = selected,
                    entry = entry,
                    birthDate = child.birthDate,
                    basis = basis,
                    onOpen = {
                        onOpen(
                            if (selected.measurementId == null) {
                                ChildFormRoute(child.id)
                            } else {
                                MeasurementFormRoute(child.id, selected.measurementId)
                            },
                        )
                    },
                )
            }
        }
        Text(
            text = stringResource(linesText(sexes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (basis != null && basis.isCorrected) CorrectedAgeNote(basis)
        ComparisonDisclaimer(corrected = basis?.isCorrected == true)
        GrowthReportButton(state)
    }
}

/**
 * In place of the curves while there are only values that are not compared: from before the due date of a child born
 * early, or of the head circumference. They can be exported all the same.
 */
@Composable
private fun ValuesWithoutCurves(state: GrowthState) {
    val reason = when {
        hasValues(state, Quantity.HEIGHT) || hasValues(state, Quantity.WEIGHT) -> R.string.growth_before_due_date
        hasValues(state, Quantity.HEAD) -> R.string.growth_report_no_curves
        else -> return
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(reason),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GrowthReportButton(state)
    }
}

/** Keeps the chart before while the next one is calculated; null until there is one. */
@Composable
private fun GrowthChartsViewModel.chartOf(request: ChartRequest): GrowthChart? {
    val calculated by produceState(initialValue = latest(request), request) { value = chart(request) }
    return calculated
}

/** One chart with its title. */
@Composable
private fun ChartPage(
    indicator: GrowthIndicator,
    sexes: List<GrowthSex>,
    chart: GrowthChart?,
    selected: GrowthDot?,
    onSelect: (GrowthDot) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        ChartTitle(indicator, sexes)
        val chartHeight = (180 + 30 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp
        if (chart == null) {
            Spacer(Modifier.height(chartHeight))
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .chartSemantics(chart, selected, onSelect),
            ) {
                GrowthPlot(chart, selected, onSelect)
            }
        }
    }
}

/** Height | Weight; nothing if there are only values of one of them. */
@Composable
private fun IndicatorSwitch(
    indicators: List<GrowthIndicator>,
    selected: GrowthIndicator,
    onChange: (GrowthIndicator) -> Unit,
) {
    if (indicators.size < 2) {
        // Keeps the ages at the end of the row.
        Spacer(Modifier.width(1.dp))
        return
    }
    SingleChoiceSegmentedButtonRow {
        indicators.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, indicators.size),
            ) {
                Text(stringResource(option.quantity.label))
            }
        }
    }
}

/** The ages shown, with a menu to change them. */
@Composable
private fun RangeMenu(range: AgeRange, onChange: (AgeRange) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(range.label)
    val description = stringResource(R.string.growth_chart_range_description, label)
    Box {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Text(label)
            Icon(
                painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                contentDescription = null,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(20.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AgeRange.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    onClick = {
                        open = false
                        onChange(option)
                    },
                    modifier = Modifier.semantics { selected = option == range },
                    trailingIcon = if (option == range) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** "Height in cm" above the chart, and whose lines are whose if there are both. */
@Composable
private fun ChartTitle(indicator: GrowthIndicator, sexes: List<GrowthSex>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val quantity = indicator.quantity
        Text(
            text = stringResource(
                R.string.growth_chart_title,
                stringResource(quantity.label),
                stringResource(quantity.unit),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sexes.size > 1) {
            curveStyles(sexes).forEach { (sex, style) -> LegendEntry(sex, style) }
        }
    }
}

@Composable
private fun LegendEntry(sex: GrowthSex, style: CurveStyle) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // Explains the look of the lines only.
        modifier = Modifier.clearAndSetSemantics {},
    ) {
        Canvas(Modifier.size(width = 24.dp, height = 12.dp)) {
            drawLine(
                color = style.color,
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = if (style.dashed) {
                    PathEffect.dashPathEffect(floatArrayOf(DASH_DP.dp.toPx(), GAP_DP.dp.toPx()))
                } else {
                    null
                },
            )
        }
        Text(
            text = stringResource(
                when (sex) {
                    GrowthSex.BOY -> R.string.growth_chart_boys
                    GrowthSex.GIRL -> R.string.growth_chart_girls
                },
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/**
 * What TalkBack gets instead of the drawing: what it shows, and actions to go through the values,
 * since a tap on a dot needs to be seen. The value below the chart is then read out.
 */
@Composable
private fun Modifier.chartSemantics(
    chart: GrowthChart,
    selected: GrowthDot?,
    onSelect: (GrowthDot) -> Unit,
): Modifier {
    val description = pluralStringResource(
        R.plurals.growth_chart_description,
        chart.dots.size,
        stringResource(chart.request.indicator.quantity.label),
        stringResource(chart.request.range.label),
        chart.dots.size,
    )
    val index = chart.dots.indexOfFirst { it.key == selected?.key }
    val actions = listOf(
        stringResource(R.string.growth_chart_earlier) to chart.dots.getOrNull(index - 1),
        stringResource(R.string.growth_chart_later) to chart.dots.getOrNull(index + 1),
    ).mapNotNull { (label, dot) ->
        dot?.let {
            CustomAccessibilityAction(label) {
                onSelect(it)
                true
            }
        }
    }
    return clearAndSetSemantics {
        contentDescription = description
        customActions = actions
    }
}

@StringRes
private fun linesText(sexes: List<GrowthSex>): Int = when (sexes.singleOrNull()) {
    GrowthSex.BOY -> R.string.growth_chart_lines_boys
    GrowthSex.GIRL -> R.string.growth_chart_lines_girls
    null -> R.string.growth_chart_lines_both
}
