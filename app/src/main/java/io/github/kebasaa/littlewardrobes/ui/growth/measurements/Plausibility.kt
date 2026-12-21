package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A value of another measurement, or of the birth. */
data class DatedValue(val date: LocalDate, val value: Double)

/**
 * A reason to ask whether a value was typed correctly. It never stops the parents from saving and
 * says nothing about the child.
 */
sealed interface Doubt {
    /** Too large or too small for any child, e.g. grams instead of kilograms. */
    data object OutOfRange : Doubt

    data class LessThan(val other: DatedValue) : Doubt

    data class MoreThan(val other: DatedValue) : Doubt
}

/**
 * Limits for typing errors (swapped digits, a missing decimal sign, the wrong unit), chosen wide
 * enough that they rarely ask without need. They are no medical reference.
 */
private class Limits(
    val possible: ClosedFloatingPointRange<Double>,
    /** How much less a later value may be than the one before. */
    val decrease: (before: Double) -> Double,
    /** How much more it may be after a number of days. */
    val increase: (before: Double, days: Long) -> Double,
)

private val Quantity.limits: Limits
    get() = when (this) {
        Quantity.HEIGHT -> Limits(30.0..210.0, { 1.0 }, { _, days -> 3 + 0.15 * days })
        // A newborn loses some weight at first; an older child is weighed with or without clothes.
        Quantity.WEIGHT -> Limits(
            possible = 0.3..200.0,
            decrease = { maxOf(0.5, 0.1 * it) },
            increase = { before, days -> maxOf(0.5, 0.05 * before) + 0.04 * days },
        )
        Quantity.HEAD -> Limits(18.0..65.0, { 1.0 }, { _, days -> 2 + 0.1 * days })
        // Children's feet are about 7 to 27 cm (sizes EU 16 to 40), and grow some 1 to 2 mm a month.
        Quantity.FOOT -> Limits(5.0..35.0, { 0.5 }, { _, days -> 1 + 0.01 * days })
    }

/** So that 70.1 → 69.1 counts as exactly 1 less. */
private const val ROUNDING = 1e-6

/**
 * Compares [value] with the values measured before and after it. [others] does not contain the
 * measurement it belongs to. Null if there is nothing to ask.
 */
fun doubtAbout(quantity: Quantity, value: Double, date: LocalDate, others: List<DatedValue>): Doubt? {
    val limits = quantity.limits
    if (value !in limits.possible) return Doubt.OutOfRange

    val earlier = others.filter { !it.date.isAfter(date) }.maxByOrNull { it.date }
    if (earlier != null) {
        val change = value - earlier.value
        val days = ChronoUnit.DAYS.between(earlier.date, date)
        if (-change > limits.decrease(earlier.value) + ROUNDING) return Doubt.LessThan(earlier)
        if (change > limits.increase(earlier.value, days) + ROUNDING) return Doubt.MoreThan(earlier)
    }
    val later = others.filter { it.date.isAfter(date) }.minByOrNull { it.date }
    if (later != null) {
        val change = later.value - value
        val days = ChronoUnit.DAYS.between(date, later.date)
        if (-change > limits.decrease(value) + ROUNDING) return Doubt.MoreThan(later)
        if (change > limits.increase(value, days) + ROUNDING) return Doubt.LessThan(later)
    }
    return null
}

/**
 * The doubts about a measurement.
 *
 * @param others the child's other measurements, newest first.
 * @param birth the weight and length at birth, if the parents entered them.
 */
fun doubtsAbout(
    details: MeasurementDetails,
    others: List<MeasurementEntity>,
    birth: MeasurementDetails?,
): Map<Quantity, Doubt> = buildMap {
    val entered = others.map { it.details } + listOfNotNull(birth)
    for (quantity in Quantity.entries) {
        val value = quantity.of(details) ?: continue
        val known = entered.mapNotNull { other ->
            quantity.of(other)?.let { DatedValue(other.date, it) }
        }
        doubtAbout(quantity, value, details.date, known)?.let { put(quantity, it) }
    }
}
