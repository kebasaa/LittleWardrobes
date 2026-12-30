package io.github.kebasaa.littlewardrobes.reference.growth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.GIRL
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable.HEIGHT
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable.LENGTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The weights by height the app ships and the calculations with them (GRO-05, work_plan.md B5). */
@RunWith(RobolectricTestRunner::class)
class WeightForHeightTest {
    private val growth =
        GrowthReferenceLoader.load(ApplicationProvider.getApplicationContext<Context>().assets).weightForHeight

    /** Weights at [GrowthReference.CHART_PERCENTILES] and at 3 SD below and above the median. */
    private class Published(
        val table: HeightTable,
        val sex: GrowthSex,
        val heightCm: Double,
        val percentiles: List<Double>,
        val minus3Sd: Double,
        val plus3Sd: Double,
    )

    /**
     * Copied from the percentile and z-score tables on the WHO's website, not calculated
     * (assets/reference/growth/SOURCES.md, "Checks"). They have one decimal.
     */
    private val published = listOf(
        Published(LENGTH, BOY, 45.0, listOf(2.1, 2.2, 2.4, 2.7, 2.9), 1.9, 3.3),
        Published(LENGTH, BOY, 75.0, listOf(8.2, 8.7, 9.5, 10.4, 11.2), 7.5, 12.3),
        Published(LENGTH, BOY, 86.5, listOf(10.2, 10.9, 11.9, 12.9, 13.9), 9.4, 15.3),
        Published(LENGTH, BOY, 110.0, listOf(15.6, 16.7, 18.3, 20.0, 21.6), 14.2, 24.1),
        Published(LENGTH, GIRL, 45.0, listOf(2.1, 2.2, 2.5, 2.7, 2.9), 1.9, 3.3),
        Published(LENGTH, GIRL, 75.0, listOf(7.8, 8.3, 9.1, 10.1, 10.9), 7.1, 12.2),
        Published(LENGTH, GIRL, 86.5, listOf(9.9, 10.6, 11.6, 12.7, 13.8), 9.0, 15.4),
        Published(LENGTH, GIRL, 110.0, listOf(15.4, 16.7, 18.3, 20.2, 22.0), 14.0, 24.7),
        Published(HEIGHT, BOY, 65.0, listOf(6.4, 6.8, 7.4, 8.1, 8.7), 5.9, 9.6),
        Published(HEIGHT, BOY, 87.0, listOf(10.5, 11.2, 12.2, 13.2, 14.2), 9.6, 15.7),
        Published(HEIGHT, BOY, 100.0, listOf(13.2, 14.1, 15.4, 16.7, 18.0), 12.1, 19.9),
        Published(HEIGHT, BOY, 120.0, listOf(18.8, 20.3, 22.4, 24.7, 26.8), 17.1, 30.1),
        Published(HEIGHT, GIRL, 65.0, listOf(6.1, 6.6, 7.2, 8.0, 8.6), 5.6, 9.7),
        Published(HEIGHT, GIRL, 87.0, listOf(10.1, 10.9, 11.9, 13.1, 14.1), 9.2, 15.8),
        Published(HEIGHT, GIRL, 100.0, listOf(12.9, 13.9, 15.2, 16.8, 18.2), 11.7, 20.3),
        Published(HEIGHT, GIRL, 120.0, listOf(19.1, 20.6, 22.8, 25.3, 27.6), 17.3, 31.2),
    )

    /** The WHO rounds to one decimal. */
    private val rounding = 0.0501

    @Test
    fun givesThePublishedWeights() {
        for (row in published) {
            val name = "${row.table} ${row.sex} ${row.heightCm} cm"
            GrowthReference.CHART_PERCENTILES.zip(row.percentiles).forEach { (percentile, weight) ->
                val actual = growth.weightAtPercentile(row.table, row.sex, row.heightCm, percentile)
                assertEquals("$name P$percentile", weight, actual!!, rounding)
            }
            val lms = growth.lmsAt(row.table, row.sex, row.heightCm)!!
            assertEquals(name, row.minus3Sd, lms.valueAt(-3.0, restricted = true)!!, rounding)
            assertEquals(name, row.plus3Sd, lms.valueAt(3.0, restricted = true)!!, rounding)
        }
    }

    @Test
    fun thePercentileIsTheInverseOfTheWeight() {
        for (table in HeightTable.entries) {
            for (sex in GrowthSex.entries) {
                for (percentile in listOf(1.0, 3.0, 50.0, 97.0, 99.9)) {
                    val weight = growth.weightAtPercentile(table, sex, 83.27, percentile)!!
                    assertEquals(percentile, growth.percentile(table, sex, 83.27, weight)!!, 1e-6)
                }
            }
        }
    }

    @Test
    fun interpolatesBetweenTheMillimetres() {
        val below = growth.lmsAt(LENGTH, BOY, 45.0)!!
        val above = growth.lmsAt(LENGTH, BOY, 45.1)!!
        assertEquals(2.441, below.m, 0.0)
        assertEquals(2.4577, above.m, 0.0)
        assertEquals((below.m + above.m) / 2, growth.lmsAt(LENGTH, BOY, 45.05)!!.m, 1e-9)
    }

    /** Below 2 years lying down, then standing until the 5th birthday, as in the curves by age. */
    @Test
    fun theAgeChoosesTheTable() {
        assertEquals(null, HeightTable.forAge(-1))
        assertEquals(LENGTH, HeightTable.forAge(0))
        assertEquals(LENGTH, HeightTable.forAge(730))
        assertEquals(HEIGHT, HeightTable.forAge(731))
        assertEquals(HEIGHT, HeightTable.forAge(1826))
        assertEquals(null, HeightTable.forAge(1827))
    }

    /** A child is 0.7 cm shorter standing: the two tables of the WHO are the same curves, moved by that much. */
    @Test
    fun theTablesDifferByTheWayOfMeasuring() {
        for (sex in GrowthSex.entries) {
            assertEquals(growth.lmsAt(LENGTH, sex, 87.7)!!.m, growth.lmsAt(HEIGHT, sex, 87.0)!!.m, 0.0)
        }
        assertTrue(growth.percentile(LENGTH, GIRL, 86.0, 12.0)!! > growth.percentile(HEIGHT, GIRL, 86.0, 12.0)!! + 5)
    }

    @Test
    fun hasNoResultOutsideTheHeightsOfTheWho() {
        for (sex in GrowthSex.entries) {
            for ((table, heights) in mapOf(LENGTH to listOf(45.0, 110.0), HEIGHT to listOf(65.0, 120.0))) {
                heights.forEach { assertNotNull(growth.percentile(table, sex, it, 10.0)) }
                for (height in listOf(heights[0] - 0.1, heights[1] + 0.1, 0.0, -80.0, Double.NaN)) {
                    assertNull(growth.lmsAt(table, sex, height))
                    assertNull(growth.percentile(table, sex, height, 10.0))
                    assertNull(growth.weightAtPercentile(table, sex, height, 50.0))
                }
            }
            for (weight in listOf(0.0, -3.0, Double.NaN)) assertNull(growth.percentile(LENGTH, sex, 60.0, weight))
        }
    }

    @Test
    fun drawsTheCurves() {
        for (table in HeightTable.entries) {
            val curves = GrowthReference.CHART_PERCENTILES.map { growth.curve(table, GIRL, it) }
            for (curve in curves) {
                assertEquals((table.lastCm - table.firstCm) * 10 + 1, curve.size)
                assertEquals(table.firstCm.toDouble(), curve.first().heightCm, 0.0)
                assertEquals(table.lastCm.toDouble(), curve.last().heightCm, 0.0)
                assertTrue(curve.zipWithNext().all { (a, b) -> a.heightCm < b.heightCm && a.weightKg < b.weightKg })
            }
            curves.zipWithNext { lower, higher ->
                assertTrue(lower.zip(higher).all { (a, b) -> a.weightKg < b.weightKg })
            }
        }
    }

    @Test
    fun drawsPartOfACurve() {
        fun heights(from: Double, to: Double, step: Int) =
            growth.curve(LENGTH, BOY, 50.0, from, to, step).map { it.heightCm }

        assertEquals(listOf(45.0, 45.4, 45.8, 46.0), heights(0.0, 46.0, 4))
        assertEquals(listOf(50.1, 50.2), heights(50.01, 50.25, 1))
        assertEquals(listOf(109.9, 110.0), heights(109.9, 150.0, 1))
        assertEquals(emptyList<Double>(), heights(110.1, 150.0, 1))
        assertEquals(emptyList<Double>(), heights(0.0, 44.0, 1))
        assertEquals(emptyList<Double>(), heights(45.0, Double.NEGATIVE_INFINITY, 1))
    }
}
