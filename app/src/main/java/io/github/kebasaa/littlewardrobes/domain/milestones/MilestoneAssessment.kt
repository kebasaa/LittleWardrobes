package io.github.kebasaa.littlewardrobes.domain.milestones

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.children.CORRECTED_UNTIL_MONTHS
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import java.time.LocalDate
import kotlin.math.roundToInt

// How the age at a milestone compares with the reference ages (REF-04, work_plan.md B6). What counts
// as the edge of a window, and how days become months, is decided only here.

/**
 * When a milestone was reached, in months since the birth. A date gives one age, in tenths of a month.
 * An approximate age gives a range: "about 9 months" is any day from turning 9 months until turning 10.
 */
data class MilestoneAge(
    val fromMonths: Double,
    /** The same as [fromMonths] for a date. For an approximate age the first age after the range. */
    val untilMonths: Double,
) {
    /** It comes from a date. */
    val isExact: Boolean get() = fromMonths == untilMonths
}

/**
 * An age in months of 30.4375 days, as the WHO counts them, rounded to tenths: the reference ages are
 * printed that way, so an edge of a window and the age on that day are the same number.
 */
fun ageInMonths(days: Int): Double = (days * 10 / GrowthReference.DAYS_PER_MONTH).roundToInt() / 10.0

/** Null for a date before the birth. */
fun milestoneAge(achieved: Achieved, birthDate: LocalDate): MilestoneAge? = milestoneAge(achieved, AgeBasis(birthDate))

/**
 * The age at a milestone as it is compared, in corrected months for a child born early (GRO-07). Null for a date
 * before the birth, and for a corrected age before the due date: then nothing is compared.
 *
 * An approximate age is entered in actual months, as parents count them. While the corrected age is used it is moved
 * back by the weeks the child was born early, and what lies before the due date is cut off.
 */
fun milestoneAge(achieved: Achieved, basis: AgeBasis): MilestoneAge? = when (achieved) {
    is Achieved.OnDate -> basis.ageDaysOn(achieved.date)
        ?.let { ageInMonths(it) }
        ?.let { MilestoneAge(it, it) }
    is Achieved.AtAge -> {
        val from = achieved.fromMonths.toDouble()
        val until = (achieved.toMonths ?: achieved.fromMonths) + 1.0
        val shift = correctedShiftMonths(basis, from)
        when {
            shift == 0.0 -> MilestoneAge(from, until)
            until - shift <= 0.0 -> null
            else -> MilestoneAge(maxOf(0.0, tenths(from - shift)), tenths(until - shift))
        }
    }
}

/**
 * By how many months an approximate age in actual months is moved back: the weeks the child was born early, while
 * the corrected age at [actualMonths] is under [CORRECTED_UNTIL_MONTHS] months; else 0.
 */
fun correctedShiftMonths(basis: AgeBasis, actualMonths: Double): Double {
    if (!basis.isCorrected) return 0.0
    val shift = basis.daysEarly / GrowthReference.DAYS_PER_MONTH
    return if (actualMonths - shift < CORRECTED_UNTIL_MONTHS) shift else 0.0
}

private fun tenths(months: Double): Double = (months * 10).roundToInt() / 10.0

/**
 * Where an age lies in relation to a window. An approximate age can lie across an edge of it. Then
 * both sides are named: the entry does not say which it was, so the app does not either.
 */
enum class AgeComparison {
    EARLIER,
    EARLIER_OR_WITHIN,
    WITHIN,
    WITHIN_OR_LATER,
    LATER,

    /** The approximate age reaches beyond both edges, so it says nothing. */
    UNKNOWN,
}

/**
 * Compares [age] with a window; both edges still belong to it. There is no such function for the
 * other kinds of reference, because they do not say where a typical range begins or ends.
 */
fun MilestoneReference.Window.compare(age: MilestoneAge): AgeComparison {
    val startsEarlier = age.fromMonths < fromMonths
    val endsLater = age.untilMonths > toMonths
    val reachesWindow = if (age.isExact) age.untilMonths >= fromMonths else age.untilMonths > fromMonths
    return when {
        !reachesWindow -> AgeComparison.EARLIER
        age.fromMonths > toMonths -> AgeComparison.LATER
        startsEarlier && endsLater -> AgeComparison.UNKNOWN
        startsEarlier -> AgeComparison.EARLIER_OR_WITHIN
        endsLater -> AgeComparison.WITHIN_OR_LATER
        else -> AgeComparison.WITHIN
    }
}

/**
 * The references to show for a child, each apart; empty for a milestone without any, or one that this
 * version of the app does not know. The gender decides whose values they are, and [referenceSex] only
 * for [Gender.NEUTRAL] (CHD-03). Where there is a window its own median is enough, so the medians of
 * other sources are left out: they come from other children and would contradict it.
 */
fun MilestoneCatalogue.referencesFor(
    milestoneKey: String,
    gender: Gender,
    referenceSex: ReferenceSex,
): List<MilestoneReference> {
    val sex = when (gender) {
        Gender.BOY -> ReferenceSex.BOY
        Gender.GIRL -> ReferenceSex.GIRL
        Gender.NEUTRAL -> referenceSex
    }
    val all = references(milestoneKey, sex)
    return if (all.any { it is MilestoneReference.Window }) {
        all.filter { it !is MilestoneReference.MedianOnly }
    } else {
        all
    }
}
