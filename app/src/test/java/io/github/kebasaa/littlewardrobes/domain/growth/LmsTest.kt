package io.github.kebasaa.littlewardrobes.domain.growth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The LMS formulas and the normal distribution (work_plan.md B5). */
class LmsTest {
    /**
     * The three children of the WHO's "Computation of centiles and z-scores for height-for-age,
     * weight-for-age and BMI-for-age" (pages 4 and 5), with the WHO's rounded results.
     */
    @Test
    fun givesTheResultsOfTheWhoExamples() {
        val child1 = Lms(-1.7862, 16.9392, 0.11070)
        assertEquals(3.24, child1.zScore(30.0, restricted = false)!!, 0.01)
        assertEquals(3.35, child1.zScore(30.0, restricted = true)!!, 0.01)
        val child2 = Lms(-1.3529, 20.4951, 0.12579)
        assertEquals(-3.96, child2.zScore(14.0, restricted = false)!!, 0.01)
        assertEquals(-3.80, child2.zScore(14.0, restricted = true)!!, 0.01)
        val child3 = Lms(-1.6318, 16.0490, 0.10038)
        assertEquals(1.47, child3.zScore(19.0, restricted = true)!!, 0.01)
    }

    @Test
    fun valueAndZScoreAreInverse() {
        val shapes = listOf(1.0, 0.35, 1e-9, 0.0, -1e-9, -0.6).map { Lms(it, 18.0, 0.14) }
        for (lms in shapes) {
            for (restricted in listOf(true, false)) {
                for (z in listOf(-3.5, -3.0, -1.2, 0.0, 0.7, 3.0, 4.0)) {
                    // Without the restriction an l of -0.6 has no values far above the median.
                    val value = lms.valueAt(z, restricted) ?: continue
                    assertEquals("$lms at $z", z, lms.zScore(value, restricted)!!, 1e-9)
                }
                assertNotNull(lms.valueAt(2.0, restricted))
            }
        }
    }

    @Test
    fun aPowerCloseToZeroIsLikeZero() {
        val zero = Lms(0.0, 10.0, 0.1)
        val almost = Lms(1e-12, 10.0, 0.1)
        assertEquals(zero.zScore(12.0, restricted = true)!!, almost.zScore(12.0, restricted = true)!!, 1e-9)
        assertEquals(zero.valueAt(1.5, restricted = true)!!, almost.valueAt(1.5, restricted = true)!!, 1e-9)
    }

    @Test
    fun impossibleInputHasNoResult() {
        val lms = Lms(1.0, 50.0, 0.04)
        for (restricted in listOf(true, false)) {
            for (value in listOf(0.0, -0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                assertNull("$value", lms.zScore(value, restricted))
            }
            for (z in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                assertNull("$z", lms.valueAt(z, restricted))
            }
            // 25 SD below the median is a height of 0.
            assertNull(lms.valueAt(-30.0, restricted))
        }
    }

    /** Well-known values of the standard normal distribution. */
    @Test
    fun knowsTheNormalDistribution() {
        assertEquals(0.5, normalCdf(0.0), 0.0)
        assertEquals(0.8413447461, normalCdf(1.0), 1e-9)
        assertEquals(0.0013498980, normalCdf(-3.0), 1e-9)
        assertEquals(0.0, normalCdf(-100.0), 0.0)
        assertEquals(1.0, normalCdf(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(0.0, normalQuantile(0.5), 1e-12)
        assertEquals(1.959963985, normalQuantile(0.975), 1e-8)
        assertEquals(-1.880793608, normalQuantile(0.03), 1e-8)
        for (share in listOf(0.0, 1.0, -0.1, Double.NaN)) {
            assertThrows(IllegalArgumentException::class.java) { normalQuantile(share) }
        }
    }
}
