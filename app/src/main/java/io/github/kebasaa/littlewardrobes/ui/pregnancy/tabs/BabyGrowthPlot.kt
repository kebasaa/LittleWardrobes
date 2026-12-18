package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import android.graphics.Paint
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.core.cartesian.CartesianChart
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.Fill
import com.patrykandpatrick.vico.core.common.Insets
import com.patrykandpatrick.vico.core.common.component.LineComponent
import com.patrykandpatrick.vico.core.common.component.ShapeComponent
import com.patrykandpatrick.vico.core.common.component.TextComponent
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber

private const val TEXT_SIZE_SP = 12f
private const val DOT_SIZE_DP = 8f

/**
 * Draws a [BabyChart] with Vico, in the look of the child's charts (ui/growth/charts/GrowthPlot.kt) but
 * with the parents' values alone. Without semantics: the screen describes it to TalkBack. Nothing can be
 * tapped, since the values are listed below.
 */
@Composable
internal fun BabyGrowthPlot(chart: BabyChart, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val weeksTitle = stringResource(R.string.pregnancy_growth_weeks)
    val plot = remember(chart, colors, weeksTitle) {
        BabyPlot(
            chart = chart,
            textColor = colors.onSurfaceVariant.toArgb(),
            gridColor = colors.outlineVariant.toArgb(),
            babyColor = colors.primary.toArgb(),
            weeksTitle = weeksTitle,
        )
    }
    key(plot) {
        CartesianChartHost(
            chart = plot.vicoChart,
            model = plot.model,
            modifier = modifier.fillMaxSize(),
            scrollState = rememberVicoScrollState(scrollEnabled = false),
        )
    }
}

private class BabyPlot(
    chart: BabyChart,
    textColor: Int,
    gridColor: Int,
    babyColor: Int,
    weeksTitle: String,
) {
    private val text = TextComponent(
        color = textColor,
        textSizeSp = TEXT_SIZE_SP,
        padding = Insets(startDp = 4f, topDp = 2f, endDp = 4f, bottomDp = 2f),
    )

    private val line = LineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(babyColor)),
                stroke = LineCartesianLayer.LineStroke.Continuous(thicknessDp = 2f, cap = Paint.Cap.ROUND),
                pointProvider = LineCartesianLayer.PointProvider.single(
                    LineCartesianLayer.Point(
                        ShapeComponent(fill = Fill(babyColor), shape = CorneredShape.Pill),
                        DOT_SIZE_DP,
                    ),
                ),
            ),
        ),
        rangeProvider = CartesianLayerRangeProvider.fixed(
            minX = chart.firstWeek.toDouble(),
            maxX = chart.lastWeek.toDouble(),
            minY = chart.axis.min,
            maxY = chart.axis.max,
        ),
    )

    val model: CartesianChartModel = CartesianChartModel(
        listOf(
            LineCartesianLayerModel.build {
                series(x = chart.dots.map { it.weeks }, y = chart.dots.map { it.value })
            },
        ),
    )

    val vicoChart: CartesianChart = CartesianChart(
        line,
        startAxis = VerticalAxis.start(
            label = text,
            valueFormatter = CartesianValueFormatter { _, value, _ -> formatNumber(value) },
            guideline = LineComponent(fill = Fill(gridColor), thicknessDp = 1f),
            itemPlacer = VerticalAxis.ItemPlacer.step(step = { chart.axis.step }),
        ),
        bottomAxis = HorizontalAxis.bottom(
            line = LineComponent(fill = Fill(gridColor), thicknessDp = 1f),
            label = text,
            valueFormatter = CartesianValueFormatter { _, weeks, _ -> formatNumber(weeks) },
            // Leaves out labels if they need more room, e.g. with large text.
            itemPlacer = HorizontalAxis.ItemPlacer.aligned(),
            titleComponent = text,
            title = weeksTitle,
        ),
        getXStep = { TICK_WEEKS.toDouble() },
    )
}
