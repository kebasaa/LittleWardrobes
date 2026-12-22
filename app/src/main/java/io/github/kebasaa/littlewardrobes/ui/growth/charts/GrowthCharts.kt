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
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.growthSexes
import io.github.kebasaa.littlewardrobes.ui.children.ChildFormRoute
import io.github.kebasaa.littlewardrobes.ui.common.ComparisonDisclaimer
import io.github.kebasaa.littlewardrobes.ui.common.CorrectedAgeNote
import io.github.kebasaa.littlewardrobes.ui.common.TextTabs
import io.github.kebasaa.littlewardrobes.ui.growth.GrowthState
import io.github.kebasaa.littlewardrobes.ui.growth.MeasurementFormRoute
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.report.hasValues
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Calculates the charts, off the main thread. */
class GrowthChartsViewModel(private val reference: Deferred<GrowthReference>) : ViewModel() {
    private val latest = mutableMapOf<Quantity, GrowthChart>()

    /** The chart if it was the last one calculated, e.g. when it is scrolled into view again. */
    internal fun latest(request: ChartRequest): GrowthChart? =
        latest[request.quantity]?.takeIf { it.request == request }

    /** Call it on the main thread. */
    internal suspend fun chart(request: ChartRequest): GrowthChart =
        latest(request)
            ?: withContext(Dispatchers.Default) { reference.await().chart(request) }
                .also { latest[request.quantity] = it }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                GrowthChartsViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.growthReference)
            }
        }
    }
}

/**
 * The child's height and weight over the WHO's growth curves (GRO-04, GRO-05), joined by a line, and the head
 * circumference and the foot length as they were entered. There is one chart at a time: the tabs or a swipe to the
 * side lead to the others. Above it is one of the values with its percentile: the latest until another is tapped, or
 * chosen with the arrows. If a value is on no curve, it says why; it shows nothing as long as nothing was measured.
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
        Quantity.entries
            .filter { hasValues(state, it) }
            // The corrected age is for the comparison: a value without curves is shown from the birth on.
            .associateWith { growthDots(child, measurements, it, if (it.indicator == null) null else basis) }
    }
    if (dots.isEmpty()) return

    // Null: what fits the child's values best.
    var chosenRange by rememberSaveable { mutableStateOf<AgeRange?>(null) }
    var chosenDot by rememberSaveable { mutableStateOf<String?>(null) }

    val quantities = dots.keys.toList()
    val pager = rememberPagerState { quantities.size }
    val scope = rememberCoroutineScope()
    // The pager notices only with its next layout that there is a chart less.
    val page = pager.targetPage.coerceIn(quantities.indices)
    val quantity = quantities[page]
    // From all of them, so that the ages stay when switching between them.
    val range = chosenRange
        ?: AgeRange.reaching(dots.values.mapNotNull { it.lastOrNull()?.ageDays }.maxOrNull() ?: 0)
    val sexes = growthSexes(child.gender, child.referenceSex)
    // All of them, so that the next one is there when the parents swipe.
    val charts = quantities.map { shown ->
        key(shown) {
            val values = dots.getValue(shown)
            if (values.isEmpty()) {
                null
            } else {
                viewModel.chartOf(ChartRequest(shown.indicator, sexes, range, values, shown))
            }
        }
    }
    fun selectedIn(chart: GrowthChart): GrowthDot? =
        chart.dots.find { it.key == chosenDot } ?: chart.dots.lastOrNull()

    val chart = charts[page]
    val selected = chart?.let { selectedIn(it) }
    val entry = state.measurements.find { it.measurement.id == selected?.measurementId }
    // Not for a measurement that was just removed, until there is a chart without it.
    val isThere = selected != null && (entry != null || selected.measurementId == null)

    Column(Modifier.fillMaxWidth()) {
        if (quantities.size > 1) {
            TextTabs(
                options = quantities,
                selected = quantity,
                onSelect = { scope.launch { pager.animateScrollToPage(quantities.indexOf(it)) } },
                modifier = Modifier.fillMaxWidth(),
            ) { stringResource(it.tabLabel) }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (chart != null && selected != null && isThere) {
                SelectedValue(
                    chart = chart,
                    dot = selected,
                    entry = entry,
                    birthDate = child.birthDate,
                    basis = basis,
                    onSelect = { chosenDot = it.key },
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
            ChartTitle(quantity) {
                if (dots.getValue(quantity).isNotEmpty()) RangeMenu(range, onChange = { chosenRange = it })
            }
            HorizontalPager(
                state = pager,
                // Asked for a chart that has just gone, too: the pager learns of it only afterwards.
                key = { index -> quantities.getOrNull(index)?.name ?: index },
                pageSpacing = 16.dp,
                verticalAlignment = Alignment.Top,
            ) { index ->
                val shown = quantities.getOrNull(index)
                if (shown != null) {
                    val shownChart = charts.getOrNull(index)
                    if (dots.getValue(shown).isEmpty()) {
                        ValuesWithoutChart(shown)
                    } else {
                        ChartPage(
                            chart = shownChart,
                            selected = shownChart?.let { selectedIn(it) },
                            onSelect = { chosenDot = it.key },
                        )
                    }
                }
            }
            if (chart != null && chart.curves.isNotEmpty()) CurvesLegend(sexes)
        }
        if (entry != null && isThere) {
            // The photos of one value have nothing to do with those of the next.
            key(entry.measurement.id) { SelectedDetails(entry) }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            val isCorrected = basis != null && basis.isCorrected && quantity.indicator != null
            if (basis != null && isCorrected) CorrectedAgeNote(basis)
            if (chart != null) ComparisonDisclaimer(corrected = isCorrected)
        }
    }
}

/** The short name on a tab. */
@get:StringRes
private val Quantity.tabLabel: Int
    get() = when (this) {
        Quantity.HEIGHT, Quantity.WEIGHT -> label
        Quantity.HEAD -> R.string.growth_tab_head
        Quantity.FOOT -> R.string.growth_tab_foot
    }

/**
 * In place of the chart while there are only values that are not compared: from before the due date of a child born
 * early. They are in the list, and can be exported.
 */
@Composable
private fun ValuesWithoutChart(quantity: Quantity) {
    Text(
        text = stringResource(quantity.withoutCurves ?: R.string.growth_before_due_date),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Keeps the chart before while the next one is calculated; null until there is one. */
@Composable
private fun GrowthChartsViewModel.chartOf(request: ChartRequest): GrowthChart? {
    val calculated by produceState(initialValue = latest(request), request) { value = chart(request) }
    return calculated
}

/** One chart, with its room while it is calculated. */
@Composable
private fun ChartPage(chart: GrowthChart?, selected: GrowthDot?, onSelect: (GrowthDot) -> Unit) {
    val height = (250 + 30 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp
    if (chart == null) {
        Spacer(Modifier.height(height))
    } else if (chart.curves.isEmpty() && chart.dots.isEmpty()) {
        // Vico cannot draw a chart without any line: no curves, and no value at the ages that were chosen.
        Box(Modifier.fillMaxWidth().height(height)) {
            Text(
                text = stringResource(R.string.growth_chart_no_values),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .chartSemantics(chart, selected, onSelect),
        ) {
            GrowthPlot(chart, selected, onSelect)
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

/** "Height in cm" above the chart, and the ages at the end of the row. */
@Composable
private fun ChartTitle(quantity: Quantity, ages: @Composable () -> Unit) {
    // With large text the ages go to a second row.
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(
                R.string.growth_chart_title,
                stringResource(quantity.label),
                stringResource(quantity.unit),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ages()
    }
}

/** What the shading and the lines behind the child's values are, and whose lines are whose if there are both. */
@Composable
private fun CurvesLegend(sexes: List<GrowthSex>) {
    if (sexes.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            curveStyles(sexes).forEach { (sex, style) -> LegendEntry(sex, style) }
        }
    }
    Text(
        text = stringResource(
            when (sexes.singleOrNull()) {
                GrowthSex.BOY -> R.string.growth_chart_shaded_boys
                GrowthSex.GIRL -> R.string.growth_chart_shaded_girls
                null -> R.string.growth_chart_lines_both
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        stringResource(chart.request.quantity.label),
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

