package io.github.kebasaa.littlewardrobes.domain.growth

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

/** Beyond this many standard deviations the share is 0 or 1 to within 1e-15. */
private const val TAIL = 8.0

/** The share of a normally distributed population below [z] standard deviations, from 0 to 1. */
internal fun normalCdf(z: Double): Double {
    require(!z.isNaN()) { "z is not a number" }
    if (z <= -TAIL) return 0.0
    if (z >= TAIL) return 1.0
    // The Taylor series z + z^3/3 + z^5/(3*5) + ..., times the density (Marsaglia 2004,
    // "Evaluating the Normal Distribution", Journal of Statistical Software 11(4)).
    var term = z
    var sum = z
    var previous = Double.NaN
    var divisor = 1
    while (sum != previous) {
        previous = sum
        divisor += 2
        term *= z * z / divisor
        sum += term
    }
    return (0.5 + sum * exp(-z * z / 2) / sqrt(2 * PI)).coerceIn(0.0, 1.0)
}

/** The inverse of [normalCdf]: the z-score below which the [share] (between 0 and 1) lies. */
internal fun normalQuantile(share: Double): Double {
    require(share > 0 && share < 1) { "Not a share between 0 and 1: $share" }
    var low = -TAIL
    var high = TAIL
    // Halves the range until it is below 1e-14.
    repeat(50) {
        val middle = (low + high) / 2
        if (normalCdf(middle) < share) low = middle else high = middle
    }
    return (low + high) / 2
}
