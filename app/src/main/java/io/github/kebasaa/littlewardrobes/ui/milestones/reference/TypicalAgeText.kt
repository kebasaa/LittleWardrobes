package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.children.Age
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.growthAgeInDays
import io.github.kebasaa.littlewardrobes.domain.milestones.AgeComparison
import io.github.kebasaa.littlewardrobes.domain.milestones.ageInMonths
import io.github.kebasaa.littlewardrobes.domain.milestones.correctedShiftMonths
import io.github.kebasaa.littlewardrobes.domain.milestones.milestoneAge
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneSex
import io.github.kebasaa.littlewardrobes.ui.children.ageText
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.milestones.record.yearsAndMonths
import java.time.LocalDate
import kotlin.math.roundToInt

// The sentences about typical ages. The reference ages are published values and not calculated by
// the app, so they name their source and do not have the look of an estimate (GEN-02).

private const val DAYS_PER_WEEK = 7

/** An age of a source: "3 weeks", "9 months", "5.6 months" or "3 years". */
internal fun typicalAgeText(resources: Resources, months: Double): String {
    val whole = months.roundToInt()
    return when {
        // "0.6 months" is hard to picture.
        months < 2 -> {
            val weeks = (months * GrowthReference.DAYS_PER_MONTH / DAYS_PER_WEEK).roundToInt()
            ageText(resources, Age.Weeks(weeks))
        }
        months != whole.toDouble() -> resources.getString(R.string.milestones_typical_months, formatNumber(months))
        whole >= 24 && whole % 12 == 0 -> ageText(resources, Age.Years(whole / 12))
        else -> ageText(resources, Age.Months(whole))
    }
}

/** "3.8 to 9.2 months" */
internal fun rangeText(resources: Resources, window: MilestoneReference.Window): String = resources.getString(
    R.string.milestones_typical_from_to,
    formatNumber(window.fromMonths),
    formatNumber(window.toMonths),
)

/** "Typical range (percentiles 1 to 99): 3.8 to 9.2 months" */
internal fun windowText(resources: Resources, window: MilestoneReference.Window): String = resources.getString(
    R.string.milestones_typical_range,
    window.lowestPercentile,
    window.highestPercentile,
    rangeText(resources, window),
)

/** "Median, not a target: 5.9 months" */
internal fun medianText(resources: Resources, months: Double): String =
    resources.getString(R.string.milestones_typical_median, typicalAgeText(resources, months))

/** What a source says, in one sentence. */
internal fun referenceText(resources: Resources, reference: MilestoneReference): String = when (reference) {
    is MilestoneReference.Window ->
        resources.getString(R.string.milestones_typical_around_range, rangeText(resources, reference))
    is MilestoneReference.MostBy -> resources.getString(
        R.string.milestones_typical_most_by,
        (reference.share * 100).roundToInt(),
        typicalAgeText(resources, reference.months),
    )
    is MilestoneReference.MedianOnly ->
        resources.getString(R.string.milestones_typical_half_by, typicalAgeText(resources, reference.medianMonths))
}

/** [text] with the children it is about, if that is only boys or only girls. */
internal fun forSex(resources: Resources, sex: MilestoneSex, text: String): String = when (sex) {
    MilestoneSex.ALL -> text
    MilestoneSex.BOY -> resources.getString(R.string.milestones_typical_boys, text)
    MilestoneSex.GIRL -> resources.getString(R.string.milestones_typical_girls, text)
}

/**
 * "Your child: 9 months", as exact as the entry; null for a date before the birth. From two years on
 * also in years, since months are hard to count then.
 *
 * @param inTenths "9.5 months" for a date: beside a range in tenths of a month, completed months
 *   could seem to be on the other side of an edge.
 */
internal fun yourChildText(
    resources: Resources,
    achieved: Achieved,
    birthDate: LocalDate,
    inTenths: Boolean,
): String? = yourChildText(resources, achieved, AgeBasis(birthDate), inTenths)

/**
 * As above; for a child whose corrected age is used it says the corrected age and the actual one (GRO-07):
 * "Your child: 6.6 months, corrected age (actual age 9.2 months)".
 */
internal fun yourChildText(resources: Resources, achieved: Achieved, basis: AgeBasis, inTenths: Boolean): String? {
    val actual = when (achieved) {
        is Achieved.OnDate -> dayAgeText(resources, basis.birthDate, achieved.date, inTenths) ?: return null
        is Achieved.AtAge -> approximateAgeText(resources, achieved.fromMonths, achieved.toMonths)
    }
    val corrected = correctedAgeText(resources, achieved, basis, inTenths)
        ?: return resources.getString(R.string.milestones_typical_your_child, actual)
    return resources.getString(R.string.corrected_age_your_child, corrected, actual)
}

/** The corrected age at [achieved]; null if the actual age counts then, or before the due date. */
private fun correctedAgeText(resources: Resources, achieved: Achieved, basis: AgeBasis, inTenths: Boolean): String? =
    when (achieved) {
        is Achieved.OnDate -> if (basis.isCorrectedOn(achieved.date) && !basis.isBeforeDueDate(achieved.date)) {
            dayAgeText(resources, checkNotNull(basis.correctedFrom), achieved.date, inTenths, fromDueDate = true)
        } else {
            null
        }
        is Achieved.AtAge -> if (correctedShiftMonths(basis, achieved.fromMonths.toDouble()) == 0.0) {
            null
        } else {
            milestoneAge(achieved, basis)?.let { age ->
                resources.getString(
                    R.string.milestones_typical_from_to,
                    formatNumber(age.fromMonths),
                    formatNumber(age.untilMonths),
                )
            }
        }
    }

/** @param fromDueDate [start] is a due date, so its day is not "the day of birth". */
private fun dayAgeText(
    resources: Resources,
    start: LocalDate,
    date: LocalDate,
    inTenths: Boolean,
    fromDueDate: Boolean = false,
): String? {
    val days = growthAgeInDays(start, date) ?: return null
    val age = ageOn(start, date) ?: return null
    return when {
        days == 0 && !fromDueDate -> resources.getString(R.string.milestones_typical_day_of_birth)
        days == 0 -> resources.getQuantityString(R.plurals.child_age_days, 0, 0)
        age is Age.Days || age is Age.Weeks -> ageText(resources, age)
        else -> {
            val completed = completedMonths(start, date)
            val text = if (inTenths) {
                resources.getString(R.string.milestones_typical_months, formatNumber(ageInMonths(days)))
            } else {
                ageText(resources, Age.Months(completed))
            }
            withYears(resources, text, completed)
        }
    }
}

private fun approximateAgeText(resources: Resources, from: Int, to: Int?): String = when {
    to != null && to > from ->
        withYears(resources, resources.getQuantityString(R.plurals.milestones_typical_between, to, from, to), from, to)
    from == 0 -> resources.getString(R.string.milestones_typical_first_month)
    else -> withYears(resources, resources.getQuantityString(R.plurals.milestones_typical_about, from, from), from)
}

/** "31 months (2 years, 7 months)" */
private fun withYears(resources: Resources, text: String, vararg months: Int): String {
    val years = months.toList().mapNotNull { yearsAndMonths(resources, it) }
    return if (years.isEmpty()) {
        text
    } else {
        resources.getString(R.string.milestones_age_in_years, text, years.joinToString(" – "))
    }
}

@get:StringRes
internal val AgeComparison.text: Int
    get() = when (this) {
        AgeComparison.EARLIER -> R.string.milestones_typical_earlier
        AgeComparison.EARLIER_OR_WITHIN -> R.string.milestones_typical_earlier_or_within
        AgeComparison.WITHIN -> R.string.milestones_typical_within
        AgeComparison.WITHIN_OR_LATER -> R.string.milestones_typical_within_or_later
        AgeComparison.LATER -> R.string.milestones_typical_later
        AgeComparison.UNKNOWN -> R.string.milestones_typical_unknown
    }
