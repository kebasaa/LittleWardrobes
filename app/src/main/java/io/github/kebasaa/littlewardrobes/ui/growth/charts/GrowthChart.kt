package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthPoint
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.birthDetails
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

// From the measurements of a child to what a chart shows (GRO-04, GRO-05). Plain functions: the
// drawing is in GrowthPlot.kt, the screen in GrowthCharts.kt.

internal val GrowthIndicator.quantity: Quantity
    get() = when (this) {
        GrowthIndicator.HEIGHT_FOR_AGE -> Quantity.HEIGHT
        GrowthIndicator.WEIGHT_FOR_AGE -> Quantity.WEIGHT
    }

/** The WHO's curves for a value; null if the app has none, as for the head circumference and the foot length. */
internal val Quantity.indicator: GrowthIndicator?
    get() = GrowthIndicator.entries.find { it.quantity == this }

/** Says that a value is only shown as entered; null if there are curves for it. */
@get:StringRes
internal val Quantity.withoutCurves: Int?
    get() = when (this) {
        Quantity.HEIGHT, Quantity.WEIGHT -> null
        Quantity.HEAD -> R.string.growth_chart_as_entered_head
        Quantity.FOOT -> R.string.growth_chart_as_entered_foot
    }

/** The ages a chart shows, from the birth on as on the WHO's own charts. */
internal enum class AgeRange(
    @param:StringRes val label: Int,
    val months: Int,
    /** The distance between the ages written below the chart. */
    val tickMonths: Int,
) {
    ONE_YEAR(R.string.growth_chart_range_1, months = 12, tickMonths = 2),
    TWO_YEARS(R.string.growth_chart_range_2, months = 24, tickMonths = 6),
    FIVE_YEARS(R.string.growth_chart_range_5, months = 60, tickMonths = 12),
    TEN_YEARS(R.string.growth_chart_range_10, months = 120, tickMonths = 24),
    NINETEEN_YEARS(R.string.growth_chart_range_19, months = 228, tickMonths = 36),
    ;

    /** Whether the ages are written in years; in months else. */
    val inYears: Boolean get() = months > 24

    companion object {
        /** The shortest range that reaches an age, else the longest. */
        fun reaching(ageDays: Int): AgeRange =
            entries.firstOrNull { ageDays / GrowthReference.DAYS_PER_MONTH <= it.months } ?: entries.last()
    }
}

/** A value of the child in a chart. */
internal data class GrowthDot(
    /** Null for the birth weight and the birth length, which belong to the profile. */
    val measurementId: String?,
    val date: LocalDate,
    val ageDays: Int,
    /** In cm or kg. */
    val value: Double,
    /** [ageDays] is the corrected age (GRO-07). */
    val corrected: Boolean = false,
    /** Only in the main chart: the height of the same day, which [value] is the weight for. */
    val heightCm: Double? = null,
    /** Only in the main chart: what it is compared with; null if the age has no place there. */
    val heightTable: HeightTable? = null,
) {
    /** The age as it is drawn: in the WHO's months. */
    val months: Double get() = monthsOf(ageDays)

    /** Tells the dots of a chart apart; the same for height and weight of one measurement. */
    val key: String get() = measurementId ?: "birth"
}

/** The value if it can be drawn. */
internal fun Quantity.drawable(details: MeasurementDetails): Double? = of(details)?.takeIf { it > 0 && it.isFinite() }

internal fun monthsOf(ageDays: Int): Double = ageDays / GrowthReference.DAYS_PER_MONTH

/** The child's values for [indicator], as those of its [quantity]. */
internal fun growthDots(
    child: ChildEntity,
    measurements: List<MeasurementEntity>,
    indicator: GrowthIndicator,
    basis: AgeBasis? = null,
): List<GrowthDot> = growthDots(child, measurements, indicator.quantity, basis)

/**
 * The child's values for [quantity], the earliest first, starting with the birth weight or
 * the birth length (GRO-01). Measurements without this value, or dated before the birth, are left out.
 *
 * For a child born early the ages are corrected ages until 2 years ([AgeBasis], GRO-07). The values from before
 * the due date, the birth weight and length among them, have no place on the WHO's curves and are left out too;
 * the list of measurements shows them as entered.
 *
 * @param measurements newest first, as `MeasurementRepository` gives them.
 * @param basis from when the ages count; the date of birth if null.
 */
internal fun growthDots(
    child: ChildEntity,
    measurements: List<MeasurementEntity>,
    quantity: Quantity,
    basis: AgeBasis? = null,
): List<GrowthDot> {
    val birthDate = child.birthDate ?: return emptyList()
    val ages = basis ?: AgeBasis(birthDate)
    val atBirth = child.birthDetails?.let { quantity.drawable(it) }?.let { value ->
        ages.ageDaysOn(birthDate)
            ?.let { GrowthDot(measurementId = null, date = birthDate, ageDays = it, value = value) }
    }
    val measured = measurements.mapNotNull { measurement ->
        val value = quantity.drawable(measurement.details)
        val ageDays = ages.ageDaysOn(measurement.date)
        if (value == null || ageDays == null) {
            null
        } else {
            val corrected = ages.isCorrectedOn(measurement.date)
            GrowthDot(measurement.id, measurement.date, ageDays, value, corrected)
        }
    }
    return (listOfNotNull(atBirth) + measured.asReversed()).sortedBy { it.ageDays }
}

/** What a chart is asked to show: one value by age, or the weight by height. */
internal sealed interface PlotRequest {
    /** Whose curves: one or both, see `growthSexes`. */
    val sexes: List<GrowthSex>
}

/** A calculated chart, whatever is below it: ages, or heights in the main chart. */
internal sealed interface PlottedChart {
    val request: PlotRequest

    val hasCurves: Boolean

    /** For each sex the percentiles from the lowest to the highest. */
    val lines: List<PlotLine>

    /** The child's values, the earliest first. */
    val dots: List<GrowthDot>

    /** What is written below the chart. */
    val bottom: ValueAxis

    /** What is written beside the chart. */
    val axis: ValueAxis

    /** By [GrowthDot.key], in the order of the sexes; none without WHO curves for the value. */
    val percentiles: Map<String, List<Double>>

    /** Where one of the [dots] is, in the units of the axes. */
    fun place(dot: GrowthDot): LinePoint
}

/** The line of a percentile as it is drawn. [points] are never empty and go from the left to the right. */
internal class PlotLine(val sex: GrowthSex, val percentile: Double, val points: List<LinePoint>)

/** What a chart by age is asked to show. */
internal data class ChartRequest(
    /** Null for a [quantity] without curves. */
    val indicator: GrowthIndicator?,
    override val sexes: List<GrowthSex>,
    val range: AgeRange,
    /** All of the child's values from [growthDots], whatever the [range]. */
    val dots: List<GrowthDot>,
    val quantity: Quantity = checkNotNull(indicator).quantity,
) : PlotRequest

/** The line of a percentile. [points] are never empty. */
internal data class ChartCurve(val sex: GrowthSex, val percentile: Double, val points: List<GrowthPoint>)

/** The values written beside or below a chart: from [min] to [max], in steps of [step]. */
internal data class ValueAxis(val min: Double, val max: Double, val step: Double)

/** Everything to draw of a chart by age, and the percentiles of the child's values. */
internal data class GrowthChart(
    override val request: ChartRequest,
    /** Where the chart ends. */
    val endMonths: Int,
    /** For each sex the percentiles from the lowest to the highest; none for a value without curves. */
    val curves: List<ChartCurve>,
    /** The child's values within the range, the earliest first. */
    override val dots: List<GrowthDot>,
    override val axis: ValueAxis,
    /** By [GrowthDot.key], in the order of the sexes; none at ages without WHO curves. */
    override val percentiles: Map<String, List<Double>>,
) : PlottedChart {
    override val hasCurves: Boolean get() = curves.isNotEmpty()

    /** Ages are in months, so that the labels are at round numbers. */
    override val bottom: ValueAxis
        get() = ValueAxis(min = 0.0, max = endMonths.toDouble(), step = request.range.tickMonths.toDouble())

    override val lines: List<PlotLine>
        get() = curves.map { curve ->
            PlotLine(curve.sex, curve.percentile, curve.points.map { LinePoint(monthsOf(it.ageDays), it.value) })
        }

    override fun place(dot: GrowthDot): LinePoint = LinePoint(dot.months, dot.value)
}

/** Calculates either kind of chart. Not for the main thread. */
internal fun GrowthReference.plottedChart(request: PlotRequest): PlottedChart = when (request) {
    is ChartRequest -> chart(request)
    is WeightForHeightRequest -> weightForHeightChart(request)
}

/** Calculates a chart. Some thousand values at most, but not for the main thread. */
internal fun GrowthReference.chart(request: ChartRequest): GrowthChart {
    val endMonths = endMonths(request.range, request.dots)
    val lastDay = floor(endMonths * GrowthReference.DAYS_PER_MONTH).toInt()
    val dots = request.dots.filter { it.months <= endMonths }
    val indicator = request.indicator
        // The values alone. The axis is the same for every range.
        ?: return GrowthChart(
            request = request,
            endMonths = endMonths,
            curves = emptyList(),
            dots = dots,
            axis = valueAxis(request.dots.map { it.value }),
            percentiles = emptyMap(),
        )
    val curves = request.sexes.flatMap { sex ->
        GrowthReference.CHART_PERCENTILES.map { percentile ->
            ChartCurve(sex, percentile, chartCurve(indicator, sex, percentile, lastDay))
        }
    }
    return GrowthChart(
        request = request,
        endMonths = endMonths,
        curves = curves,
        dots = dots,
        axis = valueAxis(curves.flatMap { curve -> curve.points.map { it.value } } + dots.map { it.value }),
        percentiles = dots.associate { dot ->
            dot.key to request.sexes.mapNotNull { percentile(indicator, it, dot.ageDays, dot.value) }
        },
    )
}

/** The longest range goes on as long as there are values, in whole years. */
private fun endMonths(range: AgeRange, dots: List<GrowthDot>): Int {
    val last = dots.lastOrNull()
    if (range != AgeRange.entries.last() || last == null) return range.months
    return maxOf(range.months, ceil(last.months / 12).toInt() * 12)
}

/** More points than that make no visible difference on a phone. */
private const val POINTS_PER_CURVE = 180

/**
 * A percentile's line until [lastDay], with about [POINTS_PER_CURVE] points whatever the range.
 * The WHO's curves have a small step at 2 and at 5 years (work_plan.md B5). Both days of each step
 * are always among the points, so that it is drawn as the step it is and not as a slope.
 */
private fun GrowthReference.chartCurve(
    indicator: GrowthIndicator,
    sex: GrowthSex,
    percentile: Double,
    lastDay: Int,
): List<GrowthPoint> {
    val stepDays = (lastDay / POINTS_PER_CURVE).coerceAtLeast(1)
    return listOf(
        0..GrowthReference.LAST_DAY_OF_LENGTH,
        GrowthReference.LAST_DAY_OF_LENGTH + 1..GrowthReference.LAST_DAY_OF_STANDARDS,
        GrowthReference.LAST_DAY_OF_STANDARDS + 1..lastAgeDays(indicator),
    ).flatMap { days ->
        curve(indicator, sex, percentile, days.first, minOf(days.last, lastDay), stepDays)
    }
}

private val AXIS_STEPS = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0)

private const val MAX_AXIS_STEPS = 8

/** Round numbers around [values], which must not be empty: the smallest of the [steps] with few enough of them. */
internal fun valueAxis(values: List<Double>, steps: List<Double> = AXIS_STEPS): ValueAxis {
    val axes = steps.map { step ->
        val min = floor(values.min() / step) * step
        ValueAxis(min = min, max = (ceil(values.max() / step) * step).coerceAtLeast(min + step), step = step)
    }
    return axes.firstOrNull { (it.max - it.min) / it.step <= MAX_AXIS_STEPS } ?: axes.last()
}
