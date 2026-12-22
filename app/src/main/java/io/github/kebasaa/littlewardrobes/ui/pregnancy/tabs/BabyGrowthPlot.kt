package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import android.graphics.Paint
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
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
import com.patrykandpatrick.vico.core.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.Fill
import com.patrykandpatrick.vico.core.common.Insets
import com.patrykandpatrick.vico.core.common.component.LineComponent
import com.patrykandpatrick.vico.core.common.component.ShapeComponent
import com.patrykandpatrick.vico.core.common.component.TextComponent
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.growth.charts.CurveLayer
import io.github.kebasaa.littlewardrobes.ui.growth.charts.LineEnd
import io.github.kebasaa.littlewardrobes.ui.growth.charts.LineNames
import io.github.kebasaa.littlewardrobes.ui.growth.charts.LinePoint
import io.github.kebasaa.littlewardrobes.ui.growth.charts.MEDIAN
import io.github.kebasaa.littlewardrobes.ui.growth.charts.MEDIAN_STROKE
import io.github.kebasaa.littlewardrobes.ui.growth.charts.ShadedCurves
import io.github.kebasaa.littlewardrobes.ui.growth.charts.shadedBands
import io.github.kebasaa.littlewardrobes.ui.growth.charts.values
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.theme.look

private const val TEXT_SIZE_SP = 12f
private const val DOT_SIZE_DP = 11f

/** The room for "P97.5" after the end of the lines, with normal text. */
private const val LINE_NAME_WIDTH_DP = 40f

/**
 * Draws a [BabyChart] with Vico, in the look of the child's charts (ui/growth/charts/GrowthPlot.kt): the
 * parents' values joined by a line, over the shaded curves of the WHO. Without semantics: the screen describes it
 * to TalkBack. Nothing can be tapped, since the values are listed below.
 */
@Composable
internal fun BabyGrowthPlot(chart: BabyChart, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val look = MaterialTheme.look
    val weeksTitle = stringResource(R.string.pregnancy_growth_weeks)
    val fontScale = LocalDensity.current.fontScale
    val lineNames = chart.curves.map { stringResource(R.string.pregnancy_growth_line, formatNumber(it.percentile)) }
    val plot = remember(chart, colors, look, weeksTitle, lineNames, fontScale) {
        BabyPlot(
            chart = chart,
            textColor = colors.onSurfaceVariant.toArgb(),
            gridColor = colors.onSurface.copy(alpha = 0.12f).toArgb(),
            babyColor = colors.primary.toArgb(),
            backgroundColor = colors.background.toArgb(),
            bandColors = listOf(look.curveOuter.toArgb(), look.curveInner.toArgb()),
            medianColor = colors.secondary.toArgb(),
            weeksTitle = weeksTitle,
            lineNames = lineNames,
            fontScale = fontScale,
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
    backgroundColor: Int,
    /** The outer and the inner band. */
    bandColors: List<Int>,
    medianColor: Int,
    weeksTitle: String,
    /** In the order of the curves. */
    lineNames: List<String>,
    fontScale: Float,
) {
    private val text = TextComponent(
        color = textColor,
        textSizeSp = TEXT_SIZE_SP,
        padding = Insets(startDp = 4f, topDp = 2f, endDp = 4f, bottomDp = 2f),
    )

    private val ranges = CartesianLayerRangeProvider.fixed(
        minX = chart.firstWeek.toDouble(),
        maxX = chart.lastWeek.toDouble(),
        minY = chart.axis.min,
        maxY = chart.axis.max,
    )

    private val background = ShadedCurves(
        bands = shadedBands(chart.curves.map { curve -> curve.dots.map { LinePoint(it.weeks, it.value) } }, bandColors),
        gridValues = chart.axis.values(),
        gridColor = gridColor,
        markColor = babyColor,
    )

    /** The only curve that is a line; null for a value without curves. */
    private val median: BabyCurve? = chart.curves.find { it.percentile == MEDIAN }

    /** Null without a median: Vico cannot draw a layer without a line. */
    private val medianLine: LineCartesianLayer? =
        median?.let { CurveLayer(listOf(CurveLayer.Style(medianColor, MEDIAN_STROKE)), ranges) }

    private val names: LineNames? = chart.curves.takeIf { it.isNotEmpty() }?.let { curves ->
        val ends = curves.zip(lineNames) { curve, name ->
            val last = curve.dots.last()
            LineEnd(last.weeks, last.value, name)
        }
        LineNames(ends, text)
    }

    private val line = LineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(babyColor)),
                stroke = LineCartesianLayer.LineStroke.Continuous(thicknessDp = 3.5f, cap = Paint.Cap.ROUND),
                pointProvider = LineCartesianLayer.PointProvider.single(
                    LineCartesianLayer.Point(
                        ShapeComponent(
                            fill = Fill(backgroundColor),
                            shape = CorneredShape.Pill,
                            strokeFill = Fill(babyColor),
                            strokeThicknessDp = 3f,
                        ),
                        DOT_SIZE_DP,
                    ),
                ),
            ),
        ),
        rangeProvider = ranges,
    )

    val model: CartesianChartModel = CartesianChartModel(
        listOfNotNull(
            median?.let { curve ->
                LineCartesianLayerModel.build {
                    series(x = curve.dots.map { it.weeks }, y = curve.dots.map { it.value })
                }
            },
            LineCartesianLayerModel.build {
                series(x = chart.dots.map { it.weeks }, y = chart.dots.map { it.value })
            },
        ),
    )

    // The baby's line is drawn last, above the curves.
    val vicoChart: CartesianChart = CartesianChart(
        *listOfNotNull(medianLine, line).toTypedArray(),
        startAxis = VerticalAxis.start(
            label = text,
            valueFormatter = CartesianValueFormatter { _, value, _ -> formatNumber(value) },
            // ShadedCurves draws them, above the bands.
            guideline = null,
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
        layerPadding = {
            CartesianLayerPadding(unscalableEndDp = if (names == null) 0f else LINE_NAME_WIDTH_DP * fontScale)
        },
        decorations = listOfNotNull(background, names),
        getXStep = { TICK_WEEKS.toDouble() },
    )
}
