package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalGrowthReference
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalMeasure
import io.github.kebasaa.littlewardrobes.domain.pregnancy.gestationalAgeOn
import io.github.kebasaa.littlewardrobes.ui.growth.charts.ValueAxis
import io.github.kebasaa.littlewardrobes.ui.growth.charts.valueAxis
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.PregnancyValue
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.numberOf
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

// From the check-ups to what the Growth tab of a pregnancy shows. Plain functions: the screen is in
// PregnancyGrowthTab.kt, the drawing in BabyGrowthPlot.kt.

/** The values of a baby that grow. The heart rate does not. */
internal val GROWING_VALUES: List<PregnancyValue> = PregnancyValue.OF_BABY - PregnancyValue.HEART_RATE

/** A value of a baby, as it was entered at a check-up. */
internal data class BabySize(val entryId: String, val date: LocalDate, val value: Double)

/**
 * What was entered for one baby, oldest first. Only the [GROWING_VALUES] of which there is any.
 *
 * @param entries oldest first, as `PregnancyRepository` gives them.
 */
internal fun babySizes(entries: List<PregnancyEntry>, babyNumber: Int): Map<PregnancyValue, List<BabySize>> =
    GROWING_VALUES.associateWith { value ->
        entries.mapNotNull { entry ->
            entry.details.babies[babyNumber]?.numberOf(value)
                ?.let { BabySize(entry.id, entry.details.date, it) }
        }
    }.filterValues { it.isNotEmpty() }

/** A dot of the chart: at 24 weeks + 3 days, [weeks] is 24.43. */
internal data class WeekDot(val weeks: Double, val value: Double)

/** A line of the WHO's fetal growth charts. [dots] are never empty. */
internal data class BabyCurve(val percentile: Double, val dots: List<WeekDot>)

/** What the WHO calls this value; null if it has no curves for it, as for the crown-rump length. */
internal val PregnancyValue.fetalMeasure: FetalMeasure?
    get() = when (this) {
        PregnancyValue.ESTIMATED_WEIGHT -> FetalMeasure.WEIGHT
        PregnancyValue.BIPARIETAL -> FetalMeasure.BIPARIETAL
        PregnancyValue.HEAD -> FetalMeasure.HEAD
        PregnancyValue.ABDOMINAL -> FetalMeasure.ABDOMEN
        PregnancyValue.FEMUR -> FetalMeasure.FEMUR
        else -> null
    }

/** The lines to draw behind the values, from the lowest to the highest; none if the WHO has none. */
internal fun FetalGrowthReference.curvesOf(value: PregnancyValue): List<BabyCurve> {
    val measure = value.fetalMeasure ?: return emptyList()
    return FetalGrowthReference.CHART_PERCENTILES.map { percentile ->
        val dots = FetalGrowthReference.WEEKS.zip(curve(measure, percentile)) { week, number ->
            WeekDot(week.toDouble(), number)
        }
        BabyCurve(percentile, dots)
    }
}

/**
 * The values over the weeks of the pregnancy, with the WHO's curves behind them. How the two relate is for the
 * parents and their midwife or doctor to see: the app says nothing about it (PREG-12).
 */
internal data class BabyChart(
    val curves: List<BabyCurve>,
    /** The earliest first, at most one for a day. */
    val dots: List<WeekDot>,
    /** The weeks shown: from [firstWeek] to [lastWeek], both multiples of [TICK_WEEKS]. */
    val firstWeek: Int,
    val lastWeek: Int,
    val axis: ValueAxis,
)

/** The distance between the weeks written below the chart. */
internal const val TICK_WEEKS = 4

private const val FEWEST_WEEKS = 2 * TICK_WEEKS

/** Up to the weight in grams. */
private val AXIS_STEPS = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0)

/**
 * All values and all of the [curves]. Null if no value has a week: without a due date, or if it is far off.
 */
internal fun babyChart(
    sizes: List<BabySize>,
    dueDate: LocalDate?,
    curves: List<BabyCurve> = emptyList(),
): BabyChart? {
    val dots = sizes
        .mapNotNull { size ->
            gestationalAgeOn(dueDate, size.date)?.let { WeekDot(it.weeks + it.days / 7.0, size.value) }
        }
        // The later one of two on the same day.
        .associateBy { it.weeks }
        .values
        .sortedBy { it.weeks }
    if (dots.isEmpty()) return null
    val shown = dots + curves.flatMap { it.dots }
    val first = floor(shown.minOf { it.weeks } / TICK_WEEKS).toInt() * TICK_WEEKS
    val last = ceil(shown.maxOf { it.weeks } / TICK_WEEKS).toInt() * TICK_WEEKS
    return BabyChart(
        curves = curves,
        dots = dots,
        firstWeek = first,
        lastWeek = last.coerceAtLeast(first + FEWEST_WEEKS),
        axis = valueAxis(shown.map { it.value }, AXIS_STEPS),
    )
}
