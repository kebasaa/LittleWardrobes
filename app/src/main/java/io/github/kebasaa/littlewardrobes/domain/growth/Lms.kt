package io.github.kebasaa.littlewardrobes.domain.growth

import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p

/**
 * How a measurement is spread among children of one age and sex, as the WHO publishes it: the
 * Box-Cox power [l], the median [m] and the coefficient of variation [s] (the LMS method of Cole
 * and Green). [m] and [s] are above 0.
 *
 * With `restricted`, the WHO's restricted application for weight is used: beyond 3 standard
 * deviations (SD), one SD counts as wide as the distance between 2 and 3 SD, because the WHO had
 * no data that far out. The formulas are in "Computation of centiles and z-scores for
 * height-for-age, weight-for-age and BMI-for-age" (see assets/reference/growth/SOURCES.md).
 */
data class Lms(val l: Double, val m: Double, val s: Double) {
    /** The z-score of [value]; null if [value] is not a number above 0. */
    fun zScore(value: Double, restricted: Boolean): Double? {
        if (!value.isFinite() || value <= 0) return null
        val logRatio = ln(value / m)
        // ((value / m)^l - 1) / (l * s), written so that it stays exact for an l close to 0.
        val z = if (l == 0.0) logRatio / s else expm1(l * logRatio) / (l * s)
        return when {
            !restricted -> z
            z > LIMIT -> LIMIT + (value - boxCox(LIMIT)) / widthAbove()
            z < -LIMIT -> -LIMIT + (value - boxCox(-LIMIT)) / widthBelow()
            else -> z
        }.takeIf { it.isFinite() }
    }

    /** The value at [z], the inverse of [zScore]; null if there is no such value above 0. */
    fun valueAt(z: Double, restricted: Boolean): Double? {
        if (!z.isFinite()) return null
        val value = when {
            restricted && z > LIMIT -> boxCox(LIMIT) + (z - LIMIT) * widthAbove()
            restricted && z < -LIMIT -> boxCox(-LIMIT) + (z + LIMIT) * widthBelow()
            else -> boxCox(z)
        }
        return value.takeIf { it.isFinite() && it > 0 }
    }

    /** The values between these and [next], as far as [part] says: 0 for these, 1 for the next. */
    internal fun towards(next: Lms, part: Double): Lms = Lms(
        l = l + part * (next.l - l),
        m = m + part * (next.m - m),
        s = s + part * (next.s - s),
    )

    /** m * (1 + l * s * z)^(1 / l); not a number where the bracket is below 0. */
    private fun boxCox(z: Double): Double = m * if (l == 0.0) exp(s * z) else exp(ln1p(l * s * z) / l)

    private fun widthAbove(): Double = boxCox(LIMIT) - boxCox(LIMIT - 1)

    private fun widthBelow(): Double = boxCox(1 - LIMIT) - boxCox(-LIMIT)

    private companion object {
        const val LIMIT = 3.0
    }
}
