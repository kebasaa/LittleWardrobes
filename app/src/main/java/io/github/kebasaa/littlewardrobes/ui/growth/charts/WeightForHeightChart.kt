package io.github.kebasaa.littlewardrobes.ui.growth.charts

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.HeightPoint
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.domain.growth.growthAgeInDays
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.birthDetails
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

// The main chart (GRO-05): the weight at a height, whatever the age. Plain functions, as in GrowthChart.kt.

/**
 * The child's weights with the heights of the same day, in the order of the dates and starting with the birth. A
 * measurement with only one of the two is left out: values of different days are never put together.
 *
 * The age only chooses the WHO's table, by the same age as in the height chart: for a child born early the corrected
 * one until 2 years (GRO-07). Values from before the due date have a place in the chart, but are not compared.
 *
 * @param measurements newest first, as `MeasurementRepository` gives them.
 * @param basis from when the ages count for the table; the date of birth if null.
 */
internal fun weightForHeightDots(
    child: ChildEntity,
    measurements: List<MeasurementEntity>,
    basis: AgeBasis? = null,
): List<GrowthDot> {
    val birthDate = child.birthDate ?: return emptyList()
    val ages = basis ?: AgeBasis(birthDate)
    fun dot(measurementId: String?, date: LocalDate, details: MeasurementDetails): GrowthDot? {
        val height = Quantity.HEIGHT.drawable(details)
        val weight = Quantity.WEIGHT.drawable(details)
        val ageDays = growthAgeInDays(birthDate, date)
        if (height == null || weight == null || ageDays == null) return null
        return GrowthDot(
            measurementId = measurementId,
            date = date,
            ageDays = ageDays,
            value = weight,
            heightCm = height,
            heightTable = ages.ageDaysOn(date)?.let { HeightTable.forAge(it) },
        )
    }

    val atBirth = child.birthDetails?.let { dot(measurementId = null, date = birthDate, details = it) }
    val measured = measurements.mapNotNull { dot(it.id, it.date, it.details) }
    return (listOfNotNull(atBirth) + measured.asReversed()).sortedBy { it.ageDays }
}

/** What the main chart is asked to show. */
internal data class WeightForHeightRequest(
    override val sexes: List<GrowthSex>,
    /** All of the child's values from [weightForHeightDots], at least one. */
    val dots: List<GrowthDot>,
) : PlotRequest

/** The line of a percentile. [points] are never empty. */
internal data class HeightCurve(val sex: GrowthSex, val percentile: Double, val points: List<HeightPoint>)

/** Everything to draw of the main chart, and the percentiles of the child's values. */
internal data class WeightForHeightChart(
    override val request: WeightForHeightRequest,
    /** For each sex the percentiles from the lowest to the highest; none if no value is compared. */
    val curves: List<HeightCurve>,
    /** Whether the curves change from lying to standing within the chart. */
    val hasStep: Boolean,
    override val dots: List<GrowthDot>,
    /** The heights in cm. */
    override val bottom: ValueAxis,
    override val axis: ValueAxis,
    override val percentiles: Map<String, List<Double>>,
) : PlottedChart {
    override val hasCurves: Boolean get() = curves.isNotEmpty()

    override val lines: List<PlotLine>
        get() = curves.map { curve ->
            PlotLine(curve.sex, curve.percentile, curve.points.map { LinePoint(it.heightCm, it.weightKg) })
        }

    override fun place(dot: GrowthDot): LinePoint = LinePoint(dot.height, dot.value)
}

/** A value from before the due date of a child born early, which is not compared (GRO-07). */
internal val GrowthDot.isBeforeDueDate: Boolean
    get() = heightTable == null && ageDays <= GrowthReference.LAST_DAY_OF_STANDARDS

/** Every dot of the main chart has a height. */
private val GrowthDot.height: Double get() = checkNotNull(heightCm)

/**
 * Where the curves change from the table for lying to the one for standing if the child's own values do not say
 * otherwise: the WHO's own calculation (R package anthro) takes a height from here on for one measured standing if it
 * does not know the age.
 */
private const val STANDING_FROM_CM = 87.0

/** One point of a curve every 4 mm: about 180 for all heights. */
private const val ROWS_PER_POINT = 4

/** Calculates the main chart. Some thousand values at most, but not for the main thread. */
internal fun GrowthReference.weightForHeightChart(request: WeightForHeightRequest): WeightForHeightChart {
    val dots = request.dots
    val percentiles = dots.associate { dot ->
        dot.key to request.sexes.mapNotNull { sex ->
            dot.heightTable?.let { weightForHeight.percentile(it, sex, dot.height, dot.value) }
        }
    }
    val compared = dots.filter { percentiles.getValue(it.key).isNotEmpty() }
    val bottom = heightAxis(dots.map { it.height })
    val change = changeOfTables(compared)
    val end = curvesEnd(dots, compared, bottom)

    var hasStep = false
    val curves = request.sexes.flatMap { sex ->
        GrowthReference.CHART_PERCENTILES.mapNotNull { percentile ->
            fun part(table: HeightTable, from: Double, to: Double): List<HeightPoint> =
                weightForHeight.curve(table, sex, percentile, from, to, ROWS_PER_POINT)

            val lying = part(HeightTable.LENGTH, bottom.min, minOf(change, end))
            // From the next row on. Both are drawn as published, with the small step between them.
            val standing = part(HeightTable.HEIGHT, maxOf(bottom.min, change + 0.01), end)
            if (lying.isNotEmpty() && standing.isNotEmpty()) hasStep = true
            (lying + standing).takeIf { it.isNotEmpty() }?.let { HeightCurve(sex, percentile, it) }
        }
    }
    return WeightForHeightChart(
        request = request,
        curves = curves,
        hasStep = hasStep,
        dots = dots,
        bottom = bottom,
        axis = valueAxis(curves.flatMap { curve -> curve.points.map { it.weightKg } } + dots.map { it.value }),
        percentiles = percentiles,
    )
}

/**
 * The height at which the curves change to those for standing: [STANDING_FROM_CM], or as close to it as leaves each
 * of the [compared] values over the curves of its own table. If that is not possible, because the child was a little
 * shorter standing than lying before, it is in the middle of the two.
 */
private fun changeOfTables(compared: List<GrowthDot>): Double {
    val lying = compared.filter { it.heightTable == HeightTable.LENGTH }.maxOfOrNull { it.height }
    val standing = compared.filter { it.heightTable == HeightTable.HEIGHT }.minOfOrNull { it.height - 0.1 }
    return when {
        lying != null && standing != null && lying > standing -> (lying + standing) / 2
        lying != null && lying > STANDING_FROM_CM -> lying
        standing != null && standing < STANDING_FROM_CM -> standing
        else -> STANDING_FROM_CM
    }
}

/**
 * Where the curves end: with the chart, or where the values from 5 years on begin, which the WHO has no curves for.
 * Without any compared value there are none.
 */
private fun curvesEnd(dots: List<GrowthDot>, compared: List<GrowthDot>, bottom: ValueAxis): Double {
    val tallest = compared.maxOfOrNull { it.height } ?: return Double.NEGATIVE_INFINITY
    val fromFive = dots.filter { it.ageDays > GrowthReference.LAST_DAY_OF_STANDARDS }.minOfOrNull { it.height }
    return if (fromFive == null) bottom.max else minOf(bottom.max, maxOf(tallest, fromFive))
}

/** The heights below the chart are multiples of this. */
private const val HEIGHT_STEP = 15.0

/**
 * The heights around those of the child, which must not be empty: from 45 cm, where the WHO's curves begin, or from
 * 60 cm if the child was taller the first time, to 75, 90 or 120 cm, or further if the child is.
 */
internal fun heightAxis(heights: List<Double>): ValueAxis {
    val min = if (heights.min() >= 60) 60.0 else minOf(45.0, floor(heights.min() / HEIGHT_STEP) * HEIGHT_STEP)
    val max = listOf(75.0, 90.0, 120.0).firstOrNull { heights.max() <= it }
        ?: (ceil(heights.max() / HEIGHT_STEP) * HEIGHT_STEP)
    val end = max.coerceAtLeast(min + 2 * HEIGHT_STEP)
    val steps = listOf(5.0, HEIGHT_STEP, 2 * HEIGHT_STEP, 4 * HEIGHT_STEP)
    return ValueAxis(min = min, max = end, step = steps.firstOrNull { (end - min) / it <= 7 } ?: steps.last())
}
