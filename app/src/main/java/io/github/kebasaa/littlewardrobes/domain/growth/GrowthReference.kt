package io.github.kebasaa.littlewardrobes.domain.growth

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** What is compared with the WHO curves. */
enum class GrowthIndicator(
    /** Whether the WHO restricts the LMS method beyond 3 standard deviations, see [Lms]. */
    internal val restricted: Boolean,
) {
    /** Height in cm, from birth to 19 years. Below 2 years the WHO's curves are for length. */
    HEIGHT_FOR_AGE(restricted = false),

    /** Weight in kg, from birth to 10 years; the WHO has no weight-for-age curves after that. */
    WEIGHT_FOR_AGE(restricted = true),
}

/** The WHO has separate curves for boys and girls. */
enum class GrowthSex { BOY, GIRL }

/**
 * The curves to compare a child with (CHD-03): those of the child's gender, or for
 * [Gender.NEUTRAL] the chosen [referenceSex], where [ReferenceSex.BOTH] gives both sets.
 */
fun growthSexes(gender: Gender, referenceSex: ReferenceSex): List<GrowthSex> = when (gender) {
    Gender.BOY -> listOf(GrowthSex.BOY)
    Gender.GIRL -> listOf(GrowthSex.GIRL)
    Gender.NEUTRAL -> when (referenceSex) {
        ReferenceSex.BOY -> listOf(GrowthSex.BOY)
        ReferenceSex.GIRL -> listOf(GrowthSex.GIRL)
        ReferenceSex.BOTH -> listOf(GrowthSex.BOY, GrowthSex.GIRL)
    }
}

/**
 * The age that [GrowthReference] takes: the days from the birth to [date], 0 on the day of the
 * birth; null if [date] is before it. Not corrected for children born early (work_plan.md Part F).
 */
fun growthAgeInDays(birthDate: LocalDate, date: LocalDate): Int? =
    ChronoUnit.DAYS.between(birthDate, date).takeIf { it in 0..Int.MAX_VALUE }?.toInt()

/** One point of a curve: the value (cm or kg) at an age. */
data class GrowthPoint(val ageDays: Int, val value: Double)

/** The WHO's values for one indicator and sex. */
class GrowthTable(
    /** The standards for 0 to 5 years: one entry per day, from day 0 to at least day 1826. */
    internal val byDay: List<Lms>,
    /** The 2007 reference from 5 years on: one entry per month, the first for month 60. */
    internal val byMonth: List<Lms>,
) {
    init {
        require(byDay.size > GrowthReference.LAST_DAY_OF_STANDARDS) { "Only ${byDay.size} days" }
        require(byMonth.size >= 2) { "Only ${byMonth.size} months" }
    }
}

/**
 * The WHO growth curves (GRO-04) and the calculations with them (work_plan.md B5): the Child Growth
 * Standards up to 5 years and the 2007 growth reference after that. It returns numbers only, never
 * a judgement, and everything it returns is an estimate to be shown as such (GEN-02).
 *
 * **Ages** are in days since the birth ([growthAgeInDays]), and follow the WHO's own calculation:
 * a month has 30.4375 days. Days 0 to 1826 (below 60 months) use the standards' entry of that day.
 * From day 1827, the fifth birthday or the day after, the 2007 reference is interpolated between
 * the months before and after. Its last month is used until it is over: height ends at day 6970, a
 * month after the 19th birthday, and weight at day 3682, a month after the 10th. For any other age
 * the result is null, never a guess.
 *
 * **Length and height:** the WHO measured children lying down below 2 years (day 730) and standing
 * from then on, which gives about 0.7 cm less. The app records one height and does not ask how it
 * was measured, so the WHO's table is used as published and no measurement is corrected. The height
 * curves therefore drop by about 0.7 cm between days 730 and 731.
 *
 * Plain numbers without Android, safe to use from any thread.
 */
class GrowthReference(
    private val tables: Map<GrowthIndicator, Map<GrowthSex, GrowthTable>>,
    /** Weight by height instead of by age, up to 5 years. */
    val weightForHeight: WeightForHeight,
) {
    init {
        GrowthIndicator.entries.forEach { indicator ->
            GrowthSex.entries.forEach { sex ->
                requireNotNull(tables[indicator]?.get(sex)) { "No table for $indicator, $sex" }
            }
        }
    }

    /** The last age with a result, the end of the curves. */
    fun lastAgeDays(indicator: GrowthIndicator): Int =
        GrowthSex.entries.minOf { sex ->
            val lastMonth = FIRST_MONTH_OF_REFERENCE + table(indicator, sex).byMonth.lastIndex
            ceil(lastMonth * DAYS_PER_MONTH).toInt() - 1
        }

    /** The WHO's values at an age; null outside the ages the WHO covers. */
    fun lmsAt(indicator: GrowthIndicator, sex: GrowthSex, ageDays: Int): Lms? {
        if (ageDays < 0 || ageDays > lastAgeDays(indicator)) return null
        val table = table(indicator, sex)
        if (ageDays <= LAST_DAY_OF_STANDARDS) return table.byDay[ageDays]
        val months = ageDays / DAYS_PER_MONTH
        val month = months.toInt()
        val before = table.byMonth[month - FIRST_MONTH_OF_REFERENCE]
        val after = table.byMonth[month + 1 - FIRST_MONTH_OF_REFERENCE]
        return before.towards(after, part = months - month)
    }

    /**
     * How many standard deviations [value] (cm or kg) is above or below the median. Null for an
     * age the WHO does not cover, or if [value] is not a number above 0.
     */
    fun zScore(indicator: GrowthIndicator, sex: GrowthSex, ageDays: Int, value: Double): Double? =
        lmsAt(indicator, sex, ageDays)?.zScore(value, indicator.restricted)

    /** The percentile of [value], from 0 to 100; null as for [zScore]. */
    fun percentile(indicator: GrowthIndicator, sex: GrowthSex, ageDays: Int, value: Double): Double? =
        zScore(indicator, sex, ageDays, value)?.let { percentileOfZScore(it) }

    /**
     * The value (cm or kg) at a z-score, the inverse of [zScore]. Null for an age the WHO does not
     * cover, or if no value above 0 has that z-score.
     */
    fun valueAtZScore(indicator: GrowthIndicator, sex: GrowthSex, ageDays: Int, zScore: Double): Double? =
        lmsAt(indicator, sex, ageDays)?.valueAt(zScore, indicator.restricted)

    /** The value at a [percentile] above 0 and below 100, the inverse of [percentile]. */
    fun valueAtPercentile(
        indicator: GrowthIndicator,
        sex: GrowthSex,
        ageDays: Int,
        percentile: Double,
    ): Double? = valueAtZScore(indicator, sex, ageDays, zScoreOfPercentile(percentile))

    /**
     * The curve of a [percentile] above 0 and below 100, for a chart: a point every [stepDays]
     * from [fromDay], and always one at [toDay]. Ages the WHO does not cover are left out.
     */
    fun curve(
        indicator: GrowthIndicator,
        sex: GrowthSex,
        percentile: Double,
        fromDay: Int = 0,
        toDay: Int = lastAgeDays(indicator),
        stepDays: Int = 1,
    ): List<GrowthPoint> {
        require(stepDays > 0) { "Not a step: $stepDays" }
        val zScore = zScoreOfPercentile(percentile)
        val first = fromDay.coerceAtLeast(0)
        val last = toDay.coerceAtMost(lastAgeDays(indicator))
        if (first > last) return emptyList()
        val days = (first until last step stepDays) + last
        return days.mapNotNull { day ->
            valueAtZScore(indicator, sex, day, zScore)?.let { GrowthPoint(day, it) }
        }
    }

    private fun table(indicator: GrowthIndicator, sex: GrowthSex): GrowthTable =
        tables.getValue(indicator).getValue(sex)

    companion object {
        /** The WHO's month: 365.25 / 12 days. */
        const val DAYS_PER_MONTH = 30.4375

        /** The last day below 2 years: until then the WHO measured the children lying down. */
        const val LAST_DAY_OF_LENGTH = 730

        /** The last day below 60 months, the end of the WHO Child Growth Standards. */
        const val LAST_DAY_OF_STANDARDS = 1826

        /** The first month of the tables of the WHO 2007 reference. */
        const val FIRST_MONTH_OF_REFERENCE = 60

        /** The percentile lines of the charts (B5). */
        val CHART_PERCENTILES: List<Double> = listOf(3.0, 15.0, 50.0, 85.0, 97.0)

        /** The percentile, from 0 to 100, of a z-score. */
        fun percentileOfZScore(zScore: Double): Double = 100 * normalCdf(zScore)

        /** The z-score of a [percentile], which must be above 0 and below 100. */
        fun zScoreOfPercentile(percentile: Double): Double = normalQuantile(percentile / 100)
    }
}
