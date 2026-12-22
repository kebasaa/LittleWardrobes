package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.core.cartesian.CartesianChart
import com.patrykandpatrick.vico.core.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.core.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.core.cartesian.marker.Interaction
import com.patrykandpatrick.vico.core.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.core.common.Fill
import com.patrykandpatrick.vico.core.common.Insets
import com.patrykandpatrick.vico.core.common.Position
import com.patrykandpatrick.vico.core.common.component.LineComponent
import com.patrykandpatrick.vico.core.common.component.ShapeComponent
import com.patrykandpatrick.vico.core.common.component.TextComponent
import com.patrykandpatrick.vico.core.common.data.ExtraStore
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.theme.look
import io.github.kebasaa.littlewardrobes.ui.theme.profileColors
import kotlin.math.abs
import kotlin.math.roundToInt

// Draws a GrowthChart with Vico. It fills the width and does not scroll: the age range does that job.

/**
 * How the WHO's lines look if there are those of both sexes: they differ in the dashes, not only in the colour. The
 * curves of one sex are shaded instead ([ShadedCurves]).
 */
internal data class CurveStyle(val color: Color, val dashed: Boolean)

internal const val DASH_DP = 5f
internal const val GAP_DP = 3f

@Composable
internal fun curveStyles(sexes: List<GrowthSex>): Map<GrowthSex, CurveStyle> {
    val colors = MaterialTheme.colorScheme
    val styles = listOf(CurveStyle(colors.outline, dashed = false), CurveStyle(colors.secondary, dashed = true))
    return sexes.zip(styles).toMap()
}

/** The chart alone, without semantics: the screen describes it to TalkBack. */
@Composable
internal fun GrowthPlot(
    chart: GrowthChart,
    selected: GrowthDot?,
    onSelect: (GrowthDot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val curveStyles = curveStyles(chart.request.sexes)
    val ageTitle = stringResource(
        if (chart.request.range.inYears) R.string.growth_chart_age_years else R.string.growth_chart_age_months,
    )
    val lineNames = GrowthReference.CHART_PERCENTILES.associateWith {
        stringResource(R.string.growth_chart_line, it.roundToInt())
    }
    // Read while drawing and tapping, so that another selection needs no new chart.
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val look = MaterialTheme.look
    val selectedColor = MaterialTheme.profileColors.tag

    val plot = remember(chart, colors, look, selectedColor, density, curveStyles, ageTitle, lineNames) {
        Plot(
            chart = chart,
            curveStyles = curveStyles,
            bandColors = listOf(look.curveOuter.toArgb(), look.curveInner.toArgb()),
            medianColor = colors.secondary.toArgb(),
            textColor = colors.onSurfaceVariant.toArgb(),
            gridColor = colors.onSurface.copy(alpha = 0.12f).toArgb(),
            childColor = colors.primary.toArgb(),
            backgroundColor = colors.background.toArgb(),
            selectedColor = selectedColor.toArgb(),
            ageTitle = ageTitle,
            lineNames = lineNames,
            fontScale = density.fontScale,
            tapDistance = TAP_DISTANCE_DP * density.density,
            selected = { currentSelected },
            onSelect = { currentOnSelect(it) },
        )
    }
    // A new host for a new chart: Vico 2.3.6 goes on sending taps to the first chart a host was given.
    key(plot) {
        CartesianChartHost(
            chart = plot.vicoChart,
            model = plot.model,
            modifier = modifier.fillMaxSize(),
            scrollState = rememberVicoScrollState(scrollEnabled = false),
        )
    }
}

private const val TAP_DISTANCE_DP = 32f
private const val TEXT_SIZE_SP = 12f
private const val DOT_SIZE_DP = 11f
private const val SELECTED_DOT_SIZE_DP = 17f
private const val DOT_RING_DP = 3f

/** The room for "P97" after the end of the lines, with normal text. */
private const val LINE_NAME_WIDTH_DP = 28f

/** The chart as Vico takes it. Ages are in months, so that the labels are at round numbers. */
private class Plot(
    private val chart: GrowthChart,
    private val curveStyles: Map<GrowthSex, CurveStyle>,
    /** The outer and the inner band. */
    bandColors: List<Int>,
    private val medianColor: Int,
    textColor: Int,
    gridColor: Int,
    childColor: Int,
    backgroundColor: Int,
    selectedColor: Int,
    ageTitle: String,
    lineNames: Map<Double, String>,
    fontScale: Float,
    tapDistance: Float,
    selected: () -> GrowthDot?,
    onSelect: (GrowthDot) -> Unit,
) {
    private val text = TextComponent(
        color = textColor,
        textSizeSp = TEXT_SIZE_SP,
        padding = Insets(startDp = 4f, topDp = 2f, endDp = 4f, bottomDp = 2f),
    )

    private val ranges = CartesianLayerRangeProvider.fixed(
        minX = 0.0,
        maxX = chart.endMonths.toDouble(),
        minY = chart.axis.min,
        maxY = chart.axis.max,
    )

    /** The curves of one sex are shaded; those of both would cover each other. */
    private val isShaded = chart.request.sexes.size == 1 && chart.curves.isNotEmpty()

    /** With two sets of lines the names would be on top of each other; the text below the chart has them. */
    private val names: LineNames? =
        if (isShaded) LineNames(chart.curves.map { it.end(lineNames) }, text) else null

    private val background = ShadedCurves(
        bands = if (isShaded) shadedBands(chart.curves.map { it.linePoints() }, bandColors) else emptyList(),
        gridValues = chart.axis.values(),
        gridColor = gridColor,
        markColor = childColor,
        marked = { selected()?.let { LinePoint(it.months, it.value) } },
    )

    /** The lines that are drawn: of the shaded curves only the one in the middle. */
    private val lines = if (isShaded) chart.curves.filter { it.percentile == MEDIAN } else chart.curves

    /** Null for a value without curves: Vico cannot draw a layer without a line. */
    private val curves: LineCartesianLayer? =
        if (lines.isEmpty()) null else CurveLayer(lines.map { it.style() }, ranges)

    private val childLine = LineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(childColor)),
                stroke = LineCartesianLayer.LineStroke.Continuous(thicknessDp = 3.5f, cap = Paint.Cap.ROUND),
                pointProvider = Dots(
                    plain = LineCartesianLayer.Point(ring(backgroundColor, childColor), DOT_SIZE_DP),
                    selected = LineCartesianLayer.Point(ring(selectedColor, childColor), SELECTED_DOT_SIZE_DP),
                    isSelected = { entry -> selected()?.isAt(entry) == true },
                ),
            ),
        ),
        rangeProvider = ranges,
    )

    /** One layer for the WHO's lines and, if there are values in the range, one for the child's. */
    val model: CartesianChartModel = CartesianChartModel(
        listOfNotNull(
            lines.takeIf { it.isNotEmpty() }?.let { lines ->
                LineCartesianLayerModel.build {
                    lines.forEach { curve ->
                        series(x = curve.points.map { monthsOf(it.ageDays) }, y = curve.points.map { it.value })
                    }
                }
            },
            chart.dots.takeIf { it.isNotEmpty() }?.let { dots ->
                LineCartesianLayerModel.build { series(x = dots.map { it.months }, y = dots.map { it.value }) }
            },
        ),
    )

    val vicoChart: CartesianChart = CartesianChart(
        *listOfNotNull(curves, childLine).toTypedArray(),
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
            valueFormatter = CartesianValueFormatter { _, months, _ ->
                formatNumber(if (chart.request.range.inYears) months / 12 else months)
            },
            // Leaves out labels if they need more room, e.g. with large text.
            itemPlacer = HorizontalAxis.ItemPlacer.aligned(),
            titleComponent = text,
            title = ageTitle,
        ),
        // Vico only asks the controller if there is a marker.
        marker = InvisibleMarker,
        layerPadding = {
            CartesianLayerPadding(
                unscalableEndDp = if (names == null) 0f else LINE_NAME_WIDTH_DP * fontScale,
            )
        },
        decorations = listOfNotNull(background, names),
        getXStep = { chart.request.range.tickMonths.toDouble() },
        markerController = TapController(tapDistance) { entry ->
            chart.dots.lastOrNull { it.isAt(entry) }?.let(onSelect)
        },
    )

    private fun ChartCurve.end(names: Map<Double, String>): LineEnd {
        val last = points.last()
        return LineEnd(monthsOf(last.ageDays), last.value, names.getValue(percentile))
    }

    private fun ChartCurve.linePoints(): List<LinePoint> = points.map { LinePoint(monthsOf(it.ageDays), it.value) }

    private fun ring(fill: Int, stroke: Int) = ShapeComponent(
        fill = Fill(fill),
        shape = CorneredShape.Pill,
        strokeFill = Fill(stroke),
        strokeThicknessDp = DOT_RING_DP,
    )

    private fun ChartCurve.style(): CurveLayer.Style {
        if (isShaded) return CurveLayer.Style(medianColor, MEDIAN_STROKE)
        val style = curveStyles.getValue(sex)
        val thickness = curveThickness(percentile)
        return CurveLayer.Style(
            color = style.color.toArgb(),
            stroke = if (style.dashed) {
                LineCartesianLayer.LineStroke.Dashed(
                    thicknessDp = thickness,
                    dashLengthDp = DASH_DP,
                    gapLengthDp = GAP_DP,
                )
            } else {
                LineCartesianLayer.LineStroke.Continuous(thicknessDp = thickness)
            },
        )
    }
}

internal const val MEDIAN = 50.0

/** The median between shaded curves. */
internal val MEDIAN_STROKE = LineCartesianLayer.LineStroke.Dashed(
    thicknessDp = 1.5f,
    dashLengthDp = DASH_DP,
    gapLengthDp = GAP_DP,
)

/** The median stands out. In dp. */
internal fun curveThickness(percentile: Double): Float = if (percentile == MEDIAN) 2f else 1f

/** The values that are written beside the chart. */
internal fun ValueAxis.values(): List<Double> = (0..((max - min) / step).roundToInt()).map { min + it * step }

/** A point of a line: at an [age] in the unit of the axis. */
internal class LinePoint(val age: Double, val value: Double)

/** The area between two lines, both from the youngest age to the oldest. */
internal class Band(val lower: List<LinePoint>, val upper: List<LinePoint>, val color: Int)

/**
 * The areas between the [curves], which go from the lowest to the highest: between the outermost, then between the
 * next ones, in [colors]. The one in the middle is a line.
 */
internal fun shadedBands(curves: List<List<LinePoint>>, colors: List<Int>): List<Band> =
    colors.take(curves.size / 2).mapIndexed { index, color ->
        Band(lower = curves[index], upper = curves[curves.lastIndex - index], color = color)
    }

/**
 * What is behind the lines of a chart: the curves of a reference as shaded bands, so that they are not taken for
 * limits, the lines of the values above them, and a mark from the selected value down to its age.
 *
 * @param marked read while drawing.
 */
internal class ShadedCurves(
    private val bands: List<Band>,
    private val gridValues: List<Double>,
    private val gridColor: Int,
    private val markColor: Int,
    private val marked: () -> LinePoint? = { null },
) : Decoration {
    private val path = Path()
    private val area = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun drawUnderLayers(context: CartesianDrawingContext) {
        with(context) {
            bands.forEach { band ->
                path.rewind()
                (band.lower + band.upper.asReversed()).forEach { point ->
                    val x = canvasX(point.age)
                    val y = canvasY(point.value)
                    if (path.isEmpty) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                area.color = band.color
                canvas.drawPath(path, area)
            }
            line.color = gridColor
            line.strokeWidth = 1f.pixels
            gridValues.forEach { value ->
                val y = canvasY(value)
                canvas.drawLine(layerBounds.left, y, layerBounds.right, y, line)
            }
            marked()?.let { point ->
                val x = canvasX(point.age)
                line.color = markColor
                line.strokeWidth = 1.5f.pixels
                canvas.drawLine(x, canvasY(point.value), x, layerBounds.bottom, line)
            }
        }
    }
}

private fun GrowthDot.isAt(entry: LineCartesianLayerModel.Entry): Boolean =
    entry.x == months && entry.y == value

/**
 * The lines of a reference, also before the birth (ui/pregnancy/tabs/BabyGrowthPlot.kt). Unlike Vico's
 * own layer it draws each line directly instead of through two bitmaps of the chart's size, which for ten
 * lines would be some 60 MB, and its points cannot be tapped: they are not the child's.
 */
internal class CurveLayer(
    private val styles: List<Style>,
    rangeProvider: CartesianLayerRangeProvider,
) : LineCartesianLayer(
    lineProvider = LineCartesianLayer.LineProvider.series(
        styles.map {
            LineCartesianLayer.Line(fill = LineCartesianLayer.LineFill.single(Fill(it.color)), stroke = it.stroke)
        },
    ),
    rangeProvider = rangeProvider,
) {
    class Style(val color: Int, val stroke: LineCartesianLayer.LineStroke)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun drawInternal(context: CartesianDrawingContext, model: LineCartesianLayerModel) {
        with(context) {
            val start = canvasX(ranges.minX)
            model.series.forEachIndexed { index, series ->
                linePath.rewind()
                forEachPointInBounds(
                    series = series,
                    drawingStart = start,
                    pointInfoMap = null,
                    drawFullLineLength = true,
                ) { _, x, y, _, _ ->
                    if (linePath.isEmpty) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                }
                val style = styles[index]
                style.stroke.apply(context, paint)
                paint.color = style.color
                canvas.drawPath(linePath, paint)
            }
        }
    }
}

/** Where an age is on the canvas, in the unit of the axis. */
private fun CartesianDrawingContext.canvasX(age: Double): Float {
    val start = if (isLtr) layerBounds.left else layerBounds.right
    val steps = ((age - ranges.minX) / ranges.xStep).toFloat()
    val distance = layerDimensions.startPadding + steps * layerDimensions.xSpacing
    return start + layoutDirectionMultiplier * distance - scroll
}

private fun CartesianDrawingContext.canvasY(value: Double): Float {
    val values = ranges.getYRange(null)
    return layerBounds.bottom - ((value - values.minY) / values.length).toFloat() * layerBounds.height()
}

/** Where a line of a reference ends: at an [age] in the unit of the axis. */
internal class LineEnd(val age: Double, val value: Double, val name: String)

/**
 * "P3" to "P97" at the ends of the lines, which for the weight may be before the end of the chart.
 *
 * @param ends from the lowest line to the highest.
 */
internal class LineNames(
    private val ends: List<LineEnd>,
    private val text: TextComponent,
) : Decoration {
    override fun drawOverLayers(context: CartesianDrawingContext) {
        with(context) {
            val positions = ends.map { canvasY(it.value) }
            val lineHeight = text.getHeight(context = context, text = ends.first().name)
            labelsWithRoom(positions, lineHeight).forEach { index ->
                text.draw(
                    context = context,
                    text = ends[index].name,
                    x = canvasX(ends[index].age),
                    y = positions[index],
                    horizontalPosition = Position.Horizontal.End,
                )
            }
        }
    }
}

/**
 * Which labels to show so that none covers another: first the one in the middle, then the outermost
 * ones, then those between. Returns their indices in [positions], which are in order.
 */
internal fun labelsWithRoom(positions: List<Float>, height: Float): List<Int> {
    if (positions.isEmpty()) return emptyList()
    val byImportance = (listOf(positions.size / 2, 0, positions.lastIndex) + positions.indices).distinct()
    val shown = mutableListOf<Int>()
    byImportance.forEach { index ->
        if (shown.all { abs(positions[it] - positions[index]) >= height }) shown += index
    }
    return shown.sorted()
}

/** Shows the tapped value with a ring. */
private class Dots(
    private val plain: LineCartesianLayer.Point,
    private val selected: LineCartesianLayer.Point,
    private val isSelected: (LineCartesianLayerModel.Entry) -> Boolean,
) : LineCartesianLayer.PointProvider {
    override fun getPoint(
        entry: LineCartesianLayerModel.Entry,
        seriesIndex: Int,
        extraStore: ExtraStore,
    ): LineCartesianLayer.Point = if (isSelected(entry)) selected else plain

    override fun getLargestPoint(extraStore: ExtraStore): LineCartesianLayer.Point = selected
}

private object InvisibleMarker : CartesianMarker

/**
 * Passes on a tap near a value of the child. Vico would show a marker while the chart is touched;
 * here the value appears below the chart instead, where it stays and can have photos.
 *
 * @param distance in pixels, to the side: above and below a value there is nothing else to tap.
 */
private class TapController(
    private val distance: Float,
    private val onTap: (LineCartesianLayerModel.Entry) -> Unit,
) : CartesianMarkerController {
    override fun shouldAcceptInteraction(interaction: Interaction, targets: List<CartesianMarker.Target>): Boolean {
        if (interaction is Interaction.Tap) {
            val tap = interaction.point
            targets.filterIsInstance<LineCartesianLayerMarkerTarget>()
                .filter { abs(it.canvasX - tap.x) <= distance }
                .flatMap { it.points }
                .minByOrNull { abs(it.canvasY - tap.y) }
                ?.let { onTap(it.entry) }
        }
        // Never a marker.
        return false
    }

    override fun shouldShowMarker(interaction: Interaction, targets: List<CartesianMarker.Target>): Boolean = false
}
