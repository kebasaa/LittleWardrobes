package io.github.kebasaa.littlewardrobes.reference.growth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.WEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.GIRL
import io.github.kebasaa.littlewardrobes.domain.growth.growthAgeInDays
import io.github.kebasaa.littlewardrobes.domain.growth.growthSexes
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The growth tables the app ships and the calculations with them (GRO-04, work_plan.md B5). */
@RunWith(RobolectricTestRunner::class)
class GrowthReferenceTest {
    private val growth =
        GrowthReferenceLoader.load(ApplicationProvider.getApplicationContext<Context>().assets)

    /** Values at [GrowthReference.CHART_PERCENTILES] and at 4 SD below and above the median. */
    private class Published(
        val indicator: GrowthIndicator,
        val sex: GrowthSex,
        val ageDays: Int,
        val percentiles: List<Double>,
        val minus4Sd: Double,
        val plus4Sd: Double,
    )

    /**
     * Copied by a script from the percentile and z-score tables on the WHO's website, not
     * calculated (assets/reference/growth/SOURCES.md, "Checks"). The WHO's tables from 5 years on
     * are by month: days 2922 and 4383 are exactly 96 and 144 months, days 3653 and 6940 are in
     * months 120 and 228, the last ones.
     */
    private val published = listOf(
        Published(HEIGHT_FOR_AGE, BOY, 0, listOf(46.324, 47.922, 49.884, 51.846, 53.445), 42.312, 57.457),
        Published(HEIGHT_FOR_AGE, BOY, 365, listOf(71.270, 73.277, 75.739, 78.202, 80.208), 66.235, 85.243),
        Published(HEIGHT_FOR_AGE, BOY, 730, listOf(82.057, 84.636, 87.802, 90.968, 93.547), 75.583, 100.020),
        Published(HEIGHT_FOR_AGE, BOY, 731, listOf(81.382, 83.962, 87.130, 90.298, 92.879), 74.904, 99.356),
        Published(HEIGHT_FOR_AGE, BOY, 1826, listOf(101.244, 105.157, 109.959, 114.762, 118.674), 91.425, 128.494),
        Published(HEIGHT_FOR_AGE, GIRL, 0, listOf(45.644, 47.217, 49.148, 51.078, 52.651), 41.697, 56.598),
        Published(HEIGHT_FOR_AGE, GIRL, 365, listOf(69.163, 71.336, 74.005, 76.673, 78.847), 63.706, 84.303),
        Published(HEIGHT_FOR_AGE, GIRL, 730, listOf(80.335, 83.058, 86.401, 89.744, 92.467), 73.499, 99.302),
        Published(HEIGHT_FOR_AGE, GIRL, 731, listOf(79.661, 82.385, 85.730, 89.074, 91.799), 72.822, 98.637),
        Published(HEIGHT_FOR_AGE, GIRL, 1826, listOf(100.475, 104.490, 109.419, 114.347, 118.363), 90.398, 128.440),
        Published(HEIGHT_FOR_AGE, BOY, 2922, listOf(116.642, 121.411, 127.265, 133.119, 137.888), 104.673, 149.857),
        Published(HEIGHT_FOR_AGE, BOY, 4383, listOf(135.754, 141.737, 149.081, 156.425, 162.408), 120.737, 177.424),
        Published(HEIGHT_FOR_AGE, BOY, 6940, listOf(162.817, 168.979, 176.543, 184.107, 190.270), 147.350, 205.736),
        Published(HEIGHT_FOR_AGE, GIRL, 2922, listOf(115.652, 120.547, 126.556, 132.565, 137.460), 103.366, 149.746),
        Published(HEIGHT_FOR_AGE, GIRL, 4383, listOf(138.368, 144.143, 151.233, 158.322, 164.098), 123.872, 178.594),
        Published(HEIGHT_FOR_AGE, GIRL, 6940, listOf(150.853, 156.376, 163.155, 169.934, 175.457), 136.991, 189.318),
        Published(WEIGHT_FOR_AGE, BOY, 0, listOf(2.507, 2.865, 3.346, 3.878, 4.350), 1.701, 5.642),
        Published(WEIGHT_FOR_AGE, BOY, 365, listOf(7.844, 8.610, 9.646, 10.798, 11.830), 6.111, 14.700),
        Published(WEIGHT_FOR_AGE, BOY, 1826, listOf(14.287, 15.962, 18.335, 21.124, 23.761), 10.671, 31.560),
        Published(WEIGHT_FOR_AGE, GIRL, 0, listOf(2.440, 2.779, 3.232, 3.729, 4.166), 1.671, 5.356),
        Published(WEIGHT_FOR_AGE, GIRL, 365, listOf(7.140, 7.891, 8.946, 10.176, 11.331), 5.505, 14.721),
        Published(WEIGHT_FOR_AGE, GIRL, 1826, listOf(13.964, 15.687, 18.218, 21.334, 24.429), 10.364, 34.176),
        Published(WEIGHT_FOR_AGE, BOY, 2922, listOf(19.763, 22.031, 25.416, 29.680, 34.033), 15.071, 48.315),
        Published(WEIGHT_FOR_AGE, BOY, 3653, listOf(23.581, 26.551, 31.159, 37.283, 43.938), 17.634, 67.829),
        Published(WEIGHT_FOR_AGE, GIRL, 2922, listOf(18.896, 21.319, 25.026, 29.849, 34.947), 13.994, 52.481),
        Published(WEIGHT_FOR_AGE, GIRL, 3653, listOf(23.676, 26.877, 31.858, 38.493, 45.700), 17.298, 71.465),
    )

    /** The WHO rounds to three decimals. */
    private val rounding = 0.00051

    @Test
    fun givesThePublishedValues() {
        for (row in published) {
            val name = "${row.indicator} ${row.sex} day ${row.ageDays}"
            GrowthReference.CHART_PERCENTILES.zip(row.percentiles).forEach { (percentile, value) ->
                val actual = growth.valueAtPercentile(row.indicator, row.sex, row.ageDays, percentile)
                assertEquals("$name P$percentile", value, actual!!, rounding)
            }
            val minus4Sd = growth.valueAtZScore(row.indicator, row.sex, row.ageDays, -4.0)!!
            val plus4Sd = growth.valueAtZScore(row.indicator, row.sex, row.ageDays, 4.0)!!
            assertEquals(name, row.minus4Sd, minus4Sd, rounding)
            assertEquals(name, row.plus4Sd, plus4Sd, rounding)
        }
    }

    @Test
    fun givesThePercentilesAndZScoresOfThePublishedValues() {
        for (row in published) {
            val name = "${row.indicator} ${row.sex} day ${row.ageDays}"
            GrowthReference.CHART_PERCENTILES.zip(row.percentiles).forEach { (percentile, value) ->
                val actual = growth.percentile(row.indicator, row.sex, row.ageDays, value)
                assertEquals("$name P$percentile", percentile, actual!!, 0.1)
            }
            assertEquals(name, -4.0, growth.zScore(row.indicator, row.sex, row.ageDays, row.minus4Sd)!!, 0.01)
            assertEquals(name, 4.0, growth.zScore(row.indicator, row.sex, row.ageDays, row.plus4Sd)!!, 0.01)
        }
    }

    @Test
    fun interpolatesBetweenTheMonths() {
        // Day 1933 is month 63.507: between the table's medians for 63 and 64 months.
        val median = growth.valueAtPercentile(HEIGHT_FOR_AGE, BOY, 1933, 50.0)!!
        val month63 = growth.lmsAt(HEIGHT_FOR_AGE, BOY, 1918)!!.m
        val month64 = growth.lmsAt(HEIGHT_FOR_AGE, BOY, 1948)!!.m
        assertEquals((month63 + month64) / 2, median, 0.02)
    }

    @Test
    fun changesToThe2007ReferenceAtFiveYears() {
        for (indicator in GrowthIndicator.entries) {
            for (sex in GrowthSex.entries) {
                val before = growth.valueAtZScore(indicator, sex, 1826, 0.0)!!
                val after = growth.valueAtZScore(indicator, sex, 1827, 0.0)!!
                // The WHO joined them closely, but not exactly (0.33 cm for girls' height).
                assertEquals("$indicator $sex", before, after, 0.4)
            }
        }
    }

    @Test
    fun hasNoResultOutsideTheAgesOfTheWho() {
        assertEquals(6970, growth.lastAgeDays(HEIGHT_FOR_AGE))
        assertEquals(3682, growth.lastAgeDays(WEIGHT_FOR_AGE))
        for (sex in GrowthSex.entries) {
            assertNotNull(growth.zScore(HEIGHT_FOR_AGE, sex, 6970, 170.0))
            assertNotNull(growth.zScore(WEIGHT_FOR_AGE, sex, 3682, 32.0))
            for (age in listOf(-1, 6971, Int.MAX_VALUE, Int.MIN_VALUE)) {
                assertNull(growth.zScore(HEIGHT_FOR_AGE, sex, age, 100.0))
                assertNull(growth.percentile(HEIGHT_FOR_AGE, sex, age, 100.0))
                assertNull(growth.valueAtZScore(HEIGHT_FOR_AGE, sex, age, 0.0))
                assertNull(growth.valueAtPercentile(HEIGHT_FOR_AGE, sex, age, 50.0))
            }
            assertNull(growth.zScore(WEIGHT_FOR_AGE, sex, 3683, 32.0))
        }
    }

    @Test
    fun impossibleMeasurementsHaveNoResult() {
        for (value in listOf(0.0, -3.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(growth.zScore(WEIGHT_FOR_AGE, GIRL, 100, value))
            assertNull(growth.percentile(HEIGHT_FOR_AGE, GIRL, 100, value))
        }
        for (percentile in listOf(0.0, 100.0, -5.0, Double.NaN)) {
            assertThrows(IllegalArgumentException::class.java) {
                growth.valueAtPercentile(HEIGHT_FOR_AGE, GIRL, 100, percentile)
            }
        }
    }

    @Test
    fun drawsWholeCurves() {
        for (indicator in GrowthIndicator.entries) {
            val curves = GrowthReference.CHART_PERCENTILES.map { growth.curve(indicator, GIRL, it) }
            for (curve in curves) {
                assertEquals((0..growth.lastAgeDays(indicator)).toList(), curve.map { it.ageDays })
            }
            curves.zipWithNext { lower, higher ->
                assertTrue(lower.zip(higher).all { (a, b) -> a.value < b.value })
            }
        }
    }

    @Test
    fun drawsPartOfACurve() {
        fun days(from: Int, to: Int, step: Int) =
            growth.curve(HEIGHT_FOR_AGE, BOY, 50.0, from, to, step).map { it.ageDays }

        assertEquals(listOf(0, 7, 14, 20), days(0, 20, 7))
        assertEquals(listOf(0, 7, 14), days(-10, 14, 7))
        assertEquals(listOf(5), days(5, 5, 30))
        assertEquals(listOf(6960, 6970), days(6960, 9000, 30))
        assertEquals(emptyList<Int>(), days(7000, 9000, 30))
        assertThrows(IllegalArgumentException::class.java) { days(0, 20, 0) }
    }

    @Test
    fun countsTheAgeInDays() {
        val birth = LocalDate.of(2024, 2, 29)
        assertEquals(0, growthAgeInDays(birth, birth))
        assertEquals(366, growthAgeInDays(birth, LocalDate.of(2025, 3, 1)))
        assertNull(growthAgeInDays(birth, birth.minusDays(1)))
        // The birthdays on which the WHO's tables end still have a result.
        assertNotNull(growth.lmsAt(HEIGHT_FOR_AGE, BOY, growthAgeInDays(birth, birth.plusYears(19))!!))
        assertNotNull(growth.lmsAt(WEIGHT_FOR_AGE, BOY, growthAgeInDays(birth, birth.plusYears(10))!!))
    }

    @Test
    fun choosesTheCurvesForAChild() {
        assertEquals(listOf(BOY), growthSexes(Gender.BOY, ReferenceSex.BOTH))
        assertEquals(listOf(GIRL), growthSexes(Gender.GIRL, ReferenceSex.BOY))
        assertEquals(listOf(BOY), growthSexes(Gender.NEUTRAL, ReferenceSex.BOY))
        assertEquals(listOf(GIRL), growthSexes(Gender.NEUTRAL, ReferenceSex.GIRL))
        assertEquals(listOf(BOY, GIRL), growthSexes(Gender.NEUTRAL, ReferenceSex.BOTH))
    }
}
