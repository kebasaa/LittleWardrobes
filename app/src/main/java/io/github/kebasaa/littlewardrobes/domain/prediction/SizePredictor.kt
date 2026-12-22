package io.github.kebasaa.littlewardrobes.domain.prediction

import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.growthSexes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Estimates which clothing size fits a child now and from when the next ones are needed
 * (PRED-01, PRED-02, work_plan.md B7). Plain calculation without Android or a clock, safe to use from
 * any thread. One prediction follows the curves day by day up to 19 years, so call it off the main
 * thread.
 *
 * **Heights.** The newest height is carried forward along the WHO curves: the child keeps its z-score
 * (its distance from the median in standard deviations, SD). A size is outgrown on the first day on
 * which that height is above the size's upper limit, the same rule as `SizeSlots.forHeight`. The
 * curves drop a little at 2 and at 5 years; a size that was reached is never given back. With
 * boys' and girls' curves together, the height is carried along each, and the mean counts.
 *
 * **Trend.** With at least [MIN_HEIGHTS] heights over at least [THREE_MONTHS] days, half of the recent
 * change of the z-score is expected to go on, up to [MAX_SHIFT] SD in all:
 *
 *     z(day) = newest z + limit(TREND_SHARE * trend * days since the newest height)
 *
 * `trend` is the median of the changes per day between any two heights at least [MIN_GAP] days apart,
 * out of those of the last year ([TREND_DAYS]), or out of the newest three if there are fewer. A
 * median, so that one odd height among several hardly counts; the limit bounds it with only three.
 * At one year 0.5 SD is about 1.2 cm. **This blend and its constants are this app's own choice, not
 * a method of the WHO.**
 *
 * **Recorded sizes.** Without any height, the newest recorded size is used. With heights, the newer of the
 * two counts: a size recorded on the day of the newest height or later replaces the size estimated from
 * it, whether it is larger or smaller. If both agree, the height stays, since it is more exact.
 *
 * A size gives no exact height. The estimate goes on from the height expected on that day (from the
 * heights, otherwise the median for the age), moved into the lower half of the size if it is not
 * there: a size is recorded when a child grows into it.
 *
 * **Age.** With neither, the ages of the size table are used.
 *
 * **Override.** The size the parents set is the current one from its date on, until they remove it. The
 * sizes after it keep their estimated days, unless the estimate was already past that size: then they
 * are counted from the override, as from a recorded size.
 *
 * **Born early.** While the corrected age counts, the age is counted from the due date and is negative before it.
 * The WHO has no curves for those days. What was measured or recorded then counts all the same, with a growth of
 * [CM_PER_WEEK_BEFORE_DUE_DATE] until the due date and along the curves from there. Without any of it, the smallest
 * size counts until the due date, then the size of a newborn. So no size is taken back on the due date. **The growth
 * per week is a rough usual value for babies born early, chosen by this app.**
 */
class SizePredictor(private val slots: SizeSlots, private val growth: GrowthReference) {
    private val lastAge = growth.lastAgeDays(HEIGHT_FOR_AGE)

    /**
     * Null if nothing can be said: no date of birth, one after [today], a child who has outgrown the
     * largest size, or one too old for the size table without any height or size.
     *
     * @param warningWeeks how far ahead "soon" reaches.
     */
    fun predict(
        history: SizeHistory,
        today: LocalDate,
        warningWeeks: Int = DEFAULT_WARNING_WEEKS,
    ): SizePrediction? {
        val birthDate = history.birthDate ?: return null
        val ageAtBirth = ageAtBirth(history, birthDate)
        val ageToday = ageInDays(history, birthDate, today) ?: return null
        val sexes = growthSexes(history.gender, history.referenceSex)
        val estimate = estimateWithoutOverride(history, birthDate, ageToday, sexes)

        val basis: SizeBasis
        val current: Int
        val outgrown: OutgrownAges
        val set = newestKnown(history.overrides.filter { !it.date.isAfter(today) })
        if (set == null) {
            basis = estimate.basis
            current = estimate.outgrown.sizeAt(ageToday)
            outgrown = estimate.outgrown
        } else {
            basis = SizeBasis.SetByParents(set.date)
            current = slots.indexOf(set.sizeKey)
            // One set before the birth counts from the birth.
            val ageSet = ageInDays(history, birthDate, set.date) ?: ageAtBirth
            outgrown = outgrownAfter(current, ageSet, estimate, sexes)
        }
        if (current > slots.all.lastIndex) return null

        fun dayAfterSize(index: Int): LocalDate? = outgrown.ages[index]?.let { birthDate.plusDays(it.toLong()) }
        val upcoming = buildList {
            for (index in current + 1..slots.all.lastIndex) {
                val from = dayAfterSize(index - 1) ?: break
                // Possible only after an override: by now this size would be outgrown as well.
                val outgrownAt = outgrown.ages[index]
                if (outgrownAt != null && outgrownAt <= ageToday) continue
                add(UpcomingSize(slots.all[index].key, from))
            }
        }
        return SizePrediction(
            basis = basis,
            currentSize = slots.all[current].key,
            outgrownFrom = dayAfterSize(current),
            upcoming = upcoming,
            soonUntil = today.plusWeeks(warningWeeks.coerceAtLeast(0).toLong()),
        )
    }

    private fun estimateWithoutOverride(
        history: SizeHistory,
        birthDate: LocalDate,
        ageToday: Int,
        sexes: List<GrowthSex>,
    ): Estimate {
        val heights = usableHeights(history, birthDate, ageToday)
        val byHeight = heights.firstOrNull()?.let { newest ->
            val basis = SizeBasis.Heights(birthDate.plusDays(newest.ageDays.toLong()), newest.isBirthLength)
            val course = courseOf(heights, sexes)
            Estimate(basis, outgrownAges(course), course)
        }
        val recorded = newestKnown(
            history.recordedSizes.filter { size ->
                ageInDays(history, birthDate, size.date)?.let { it <= ageToday } ?: false
            },
        )
        if (recorded == null) return byHeight ?: byAge(birthDate)

        val recordedAge = daysBetween(birthDate, recorded.date)
        val size = slots.indexOf(recorded.sizeKey)
        if (byHeight != null) {
            val isOlder = recordedAge < heights.first().ageDays
            if (isOlder || byHeight.outgrown.sizeAt(recordedAge) == size) return byHeight
        }
        val course = courseFromSize(size, recordedAge, byHeight?.course, sexes)
        return Estimate(SizeBasis.RecordedSize(recorded.date, recorded.sizeKey), outgrownAges(course), course)
    }

    /** The ages at which the sizes after an override are outgrown, see "Override" above. */
    private fun outgrownAfter(
        size: Int,
        ageSet: Int,
        estimate: Estimate,
        sexes: List<GrowthSex>,
    ): OutgrownAges {
        val course = estimate.course
        val keepsEstimate = course != null &&
            (course.startAge > ageSet || estimate.outgrown.sizeAt(ageSet) <= size)
        return if (keepsEstimate) {
            estimate.outgrown
        } else {
            outgrownAges(courseFromSize(size, ageSet, course, sexes))
        }
    }

    /** Newest first, one for each day, without impossible ones. */
    private fun usableHeights(history: SizeHistory, birthDate: LocalDate, ageToday: Int): List<Height> {
        val measured = history.heights.mapNotNull { (date, cm) ->
            val age = ageInDays(history, birthDate, date)
            if (age == null || cm == null) null else Height(age, cm, isBirthLength = false)
        }
        val atBirth = history.birthLengthCm?.let { Height(ageAtBirth(history, birthDate), it, isBirthLength = true) }
        return (measured + listOfNotNull(atBirth))
            .filter { it.ageDays <= ageToday && it.cm in POSSIBLE_CM }
            .sortedByDescending { it.ageDays }
            .distinctBy { it.ageDays }
    }

    /** The newest size that this version of the app knows. */
    private fun newestKnown(sizes: List<DatedSize>): DatedSize? =
        sizes.filter { it.sizeKey in slots }.maxByOrNull { it.date }

    private fun byAge(birthDate: LocalDate): Estimate {
        val ages = slots.all.map { daysBetween(birthDate, birthDate.plusMonths(it.ageToMonths.toLong())) }
        return Estimate(SizeBasis.Age, OutgrownAges(ages), course = null)
    }

    private fun daysBetween(from: LocalDate, to: LocalDate): Int = ChronoUnit.DAYS.between(from, to).toInt()

    /** 0, or how many days before the due date a child was born whose age counts from it, as a negative number. */
    private fun ageAtBirth(history: SizeHistory, birthDate: LocalDate): Int =
        history.bornOn?.let { daysBetween(birthDate, it).coerceAtMost(0) } ?: 0

    /** The age on [date], see "Born early" above; null before the birth. */
    private fun ageInDays(history: SizeHistory, birthDate: LocalDate, date: LocalDate): Int? =
        daysBetween(birthDate, date).takeIf { it >= ageAtBirth(history, birthDate) }

    /** @param heights newest first, not empty. */
    private fun courseOf(heights: List<Height>, sexes: List<GrowthSex>): HeightCourse {
        val newest = heights.first()
        fun beforeDueDate(age: Int): Double = newest.cm + (age - newest.ageDays) * CM_PER_WEEK_BEFORE_DUE_DATE / 7
        // From where the curves are followed: the newest height, or the due date if it is from before that.
        val startAge = newest.ageDays.coerceAtLeast(0)
        val startCm = if (newest.ageDays < 0) beforeDueDate(0) else newest.cm
        val lines = sexes.mapNotNull { sex ->
            growth.zScore(HEIGHT_FOR_AGE, sex, startAge, startCm)
                ?.let { GrowthLine(sex, it, trendPerDay(heights, sex)) }
        }
        return HeightCourse(newest.ageDays, newest.cm) { age ->
            val projected = lines.mapNotNull { line ->
                val shift = (TREND_SHARE * line.trendPerDay * (age - startAge)).coerceIn(-MAX_SHIFT, MAX_SHIFT)
                growth.valueAtZScore(HEIGHT_FOR_AGE, line.sex, age, line.zScore + shift)
            }
            when {
                age < 0 -> beforeDueDate(age)
                projected.size < sexes.size -> null
                else -> projected.average()
            }
        }
    }

    /** The change of the z-score per day, 0 without enough heights; see "Trend" above. */
    private fun trendPerDay(heights: List<Height>, sex: GrowthSex): Double {
        val newest = heights.first()
        val recent = heights.filterIndexed { index, height ->
            index < MIN_HEIGHTS || newest.ageDays - height.ageDays <= TREND_DAYS
        }
        if (recent.size < MIN_HEIGHTS || newest.ageDays - recent.last().ageDays < THREE_MONTHS) return 0.0

        val changes = mutableListOf<Double>()
        for ((index, later) in recent.withIndex()) {
            val laterScore = growth.zScore(HEIGHT_FOR_AGE, sex, later.ageDays, later.cm) ?: continue
            for (earlier in recent.drop(index + 1)) {
                val days = later.ageDays - earlier.ageDays
                if (days < MIN_GAP) continue
                val earlierScore = growth.zScore(HEIGHT_FOR_AGE, sex, earlier.ageDays, earlier.cm) ?: continue
                changes += (laterScore - earlierScore) / days
            }
        }
        if (changes.isEmpty()) return 0.0
        changes.sort()
        return (changes[(changes.size - 1) / 2] + changes[changes.size / 2]) / 2
    }

    /**
     * The course of a child who wears a size from an age on, see "Recorded sizes" above.
     *
     * @param expected the course of the heights, if there are any; otherwise the median is used.
     */
    private fun courseFromSize(
        size: Int,
        ageDays: Int,
        expected: HeightCourse?,
        sexes: List<GrowthSex>,
    ): HeightCourse {
        val slot = slots.all[size]
        val lowest = slot.heightFromCm.toDouble()
        val middle = (slot.heightFromCm + slot.heightToCm) / 2.0
        val height = expected?.heightAt(ageDays) ?: median(sexes, ageDays) ?: lowest
        return courseOf(listOf(Height(ageDays, height.coerceIn(lowest, middle), isBirthLength = false)), sexes)
    }

    private fun median(sexes: List<GrowthSex>, ageDays: Int): Double? {
        val medians = sexes.mapNotNull { growth.valueAtZScore(HEIGHT_FOR_AGE, it, ageDays, 0.0) }
        return if (medians.isEmpty()) null else medians.average()
    }

    /** Follows a course day by day and never returns to a smaller size. */
    private fun outgrownAges(course: HeightCourse): OutgrownAges {
        val ages = arrayOfNulls<Int>(slots.all.size)
        var size = 0
        var age = course.startAge
        while (size < ages.size) {
            val height = course.heightAt(age) ?: break
            while (size < ages.size && height > slots.all[size].heightToCm) {
                ages[size] = age
                size++
            }
            age++
            if (age > lastAge) break
        }
        return OutgrownAges(ages.toList())
    }

    private class Height(val ageDays: Int, val cm: Double, val isBirthLength: Boolean)

    /** A child's place on the curves of one sex. */
    private class GrowthLine(val sex: GrowthSex, val zScore: Double, val trendPerDay: Double)

    /** The estimated heights from [startAge] on, starting with a known [startCm]. */
    private class HeightCourse(
        val startAge: Int,
        private val startCm: Double,
        private val projected: (ageDays: Int) -> Double?,
    ) {
        /** Null for an age the WHO does not cover. */
        fun heightAt(ageDays: Int): Double? = if (ageDays == startAge) startCm else projected(ageDays)
    }

    /**
     * The age in days from which each size no longer fits, in the order of the sizes; null where that is
     * not foreseeable. For sizes outgrown before the course began, it is the age at its start.
     */
    private class OutgrownAges(val ages: List<Int?>) {
        /** The position of the size at an age; one after the last if the largest is outgrown. */
        fun sizeAt(ageDays: Int): Int =
            ages.indexOfFirst { it == null || it > ageDays }.let { if (it < 0) ages.size else it }
    }

    /** @param course null if only the age is known. */
    private class Estimate(val basis: SizeBasis, val outgrown: OutgrownAges, val course: HeightCourse?)

    companion object {
        /** The warning window unless the parents choose another one. */
        const val DEFAULT_WARNING_WEEKS = 6

        private const val MIN_HEIGHTS = 3
        private const val THREE_MONTHS = 90
        private const val TREND_DAYS = 365
        private const val MIN_GAP = 30
        private const val TREND_SHARE = 0.5
        private const val MAX_SHIFT = 0.5

        /** See "Born early" above. */
        private const val CM_PER_WEEK_BEFORE_DUE_DATE = 1.0

        /** Anything else is a typing error, e.g. metres instead of centimetres. */
        private val POSSIBLE_CM = 20.0..250.0
    }
}
