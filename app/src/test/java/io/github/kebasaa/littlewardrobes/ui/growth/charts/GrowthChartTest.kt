package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.WEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.GIRL
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** From measurements to what a chart shows (WP-3.3), with the WHO tables the app ships. */
@RunWith(RobolectricTestRunner::class)
class GrowthChartTest {
    private val growth =
        GrowthReferenceLoader.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private val birth = LocalDate.of(2025, 1, 10)

    private val child = ChildEntity(id = "anna", birthDate = birth, birthWeightG = 3400)

    private fun measured(id: String, ageDays: Long, height: Double? = null, weight: Double? = null) =
        MeasurementEntity(id, childId = "anna", date = birth.plusDays(ageDays), heightCm = height, weightKg = weight)

    private fun dot(ageDays: Int, value: Double) =
        GrowthDot("day $ageDays", birth.plusDays(ageDays.toLong()), ageDays, value)

    private fun days(curve: ChartCurve): List<Int> = curve.points.map { it.ageDays }

    @Test
    fun theBirthWeightIsTheFirstWeight() {
        val newestFirst = listOf(measured("b", 120, weight = 6.4), measured("a", 33, height = 54.0, weight = 4.3))
        assertEquals(
            listOf(
                GrowthDot(null, birth, 0, 3.4),
                GrowthDot("a", birth.plusDays(33), 33, 4.3),
                GrowthDot("b", birth.plusDays(120), 120, 6.4),
            ),
            growthDots(child, newestFirst, WEIGHT_FOR_AGE),
        )
        // It is no height.
        assertEquals(listOf("a"), growthDots(child, newestFirst, HEIGHT_FOR_AGE).map { it.measurementId })
        assertEquals(
            listOf("a", "b"),
            growthDots(child.copy(birthWeightG = null), newestFirst, WEIGHT_FOR_AGE).map { it.measurementId },
        )
    }

    @Test
    fun theBirthLengthIsTheFirstHeight() {
        val withLength = child.copy(birthLengthCm = 50.5)
        val newestFirst = listOf(measured("a", 33, height = 54.0, weight = 4.3))
        assertEquals(
            listOf(GrowthDot(null, birth, 0, 50.5), GrowthDot("a", birth.plusDays(33), 33, 54.0)),
            growthDots(withLength, newestFirst, HEIGHT_FOR_AGE),
        )
        assertEquals(listOf(3.4, 4.3), growthDots(withLength, newestFirst, WEIGHT_FOR_AGE).map { it.value })
        // Also as the only value, and the only one of the two.
        val onlyLength = withLength.copy(birthWeightG = null)
        assertEquals(listOf(50.5), growthDots(onlyLength, emptyList(), HEIGHT_FOR_AGE).map { it.value })
        assertEquals(emptyList<GrowthDot>(), growthDots(onlyLength, emptyList(), WEIGHT_FOR_AGE))
    }

    /** After a merge of two phones a measurement can have no value at all, and a birth date can change. */
    @Test
    fun valuesThatCannotBeDrawnAreLeftOut() {
        val rows = listOf(
            measured("empty", 50),
            measured("other", 40, weight = 4.0),
            measured("early", -3, height = 50.0),
        )
        assertEquals(emptyList<GrowthDot>(), growthDots(child, rows, HEIGHT_FOR_AGE))
        assertEquals(emptyList<GrowthDot>(), growthDots(child.copy(birthDate = null), rows, WEIGHT_FOR_AGE))
    }

    /** Of several on one day, the birth weight stays the first and the newest measurement the last. */
    @Test
    fun valuesOfOneDayKeepTheirOrder() {
        val newestFirst = listOf(measured("second", 0, weight = 3.3), measured("first", 0, weight = 3.35))
        assertEquals(
            listOf(null, "first", "second"),
            growthDots(child, newestFirst, WEIGHT_FOR_AGE).map { it.measurementId },
        )
    }

    @Test
    fun theShortestRangeWithAllValuesIsShown() {
        mapOf(
            0 to AgeRange.ONE_YEAR,
            365 to AgeRange.ONE_YEAR,
            366 to AgeRange.TWO_YEARS,
            1826 to AgeRange.FIVE_YEARS,
            1827 to AgeRange.TEN_YEARS,
            3653 to AgeRange.NINETEEN_YEARS,
            9000 to AgeRange.NINETEEN_YEARS,
        ).forEach { (ageDays, range) -> assertEquals("$ageDays days", range, AgeRange.reaching(ageDays)) }
    }

    @Test
    fun aChartHasTheFiveCurvesOfTheWho() {
        val chart = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(GIRL), AgeRange.ONE_YEAR, listOf(dot(205, 68.5))))

        assertEquals(listOf(3.0, 15.0, 50.0, 85.0, 97.0), chart.curves.map { it.percentile })
        chart.curves.forEach { curve ->
            assertEquals(0, days(curve).first())
            assertEquals(365, days(curve).last())
            curve.points.forEach { point ->
                val exact = growth.valueAtPercentile(HEIGHT_FOR_AGE, GIRL, point.ageDays, curve.percentile)
                assertEquals(exact!!, point.value, 1e-9)
            }
        }
        assertEquals(12, chart.endMonths)
        assertEquals(ValueAxis(min = 45.0, max = 80.0, step = 5.0), chart.axis)
    }

    @Test
    fun bothSexesHaveTheirOwnCurvesAndPercentiles() {
        val dot = dot(205, 68.5)
        val chart = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(BOY, GIRL), AgeRange.TWO_YEARS, listOf(dot)))

        assertEquals(List(5) { BOY } + List(5) { GIRL }, chart.curves.map { it.sex })
        val percentiles = chart.percentiles.getValue(dot.key)
        assertEquals(growth.percentile(HEIGHT_FOR_AGE, BOY, 205, 68.5)!!, percentiles[0], 1e-9)
        assertEquals(growth.percentile(HEIGHT_FOR_AGE, GIRL, 205, 68.5)!!, percentiles[1], 1e-9)
        // Girls are a little shorter, so the same height is further up among them.
        assertTrue(percentiles[1] > percentiles[0])
    }

    @Test
    fun aValueWithoutCurvesIsShownAlone() {
        val dots = listOf(dot(33, 37.5), dot(205, 43.0))
        val chart = growth.chart(ChartRequest(null, listOf(GIRL), AgeRange.ONE_YEAR, dots, Quantity.HEAD))

        assertEquals(emptyList<ChartCurve>(), chart.curves)
        assertEquals(dots, chart.dots)
        assertEquals(emptyMap<String, List<Double>>(), chart.percentiles)
        assertEquals(ValueAxis(min = 37.0, max = 43.0, step = 1.0), chart.axis)
    }

    @Test
    fun theCurvesAreShadedFromTheOutermostToTheMiddle() {
        val curves = (1..5).map { listOf(LinePoint(0.0, it.toDouble())) }
        val bands = shadedBands(curves, colors = listOf(10, 20))

        assertEquals(listOf(10, 20), bands.map { it.color })
        assertEquals(listOf(1.0, 2.0), bands.map { it.lower.single().value })
        assertEquals(listOf(5.0, 4.0), bands.map { it.upper.single().value })
        assertEquals(listOf(45.0, 50.0, 55.0), ValueAxis(min = 45.0, max = 55.0, step = 5.0).values())
    }

    /** A child of 19 needs no daily values, and the chart of a baby no less than every second day. */
    @Test
    fun theCurvesAreAsFineAsTheRangeNeeds() {
        AgeRange.entries.forEach { range ->
            val chart = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(BOY), range, listOf(dot(10, 51.0))))
            val count = chart.curves.first().points.size
            assertTrue("$range: $count points", count in 150..200)
        }
    }

    /** The steps at 2 and at 5 years are the WHO's and stay steps: from one day to the next. */
    @Test
    fun theStepsOfTheWhoCurvesAreKept() {
        val dots = listOf(dot(10, 51.0))
        val height = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(BOY), AgeRange.NINETEEN_YEARS, dots))
        val median = height.curves.single { it.percentile == 50.0 }
        assertTrue(days(median).containsAll(listOf(730, 731, 1826, 1827)))
        val values = median.points.associate { it.ageDays to it.value }
        assertEquals(87.802 - 87.130, values.getValue(730) - values.getValue(731), 0.002)

        // The first two years end before the step.
        val lying = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(BOY), AgeRange.TWO_YEARS, dots))
        assertEquals(730, days(lying.curves.first()).last())
        // No day twice: Vico draws in the order of the ages.
        height.curves.forEach { curve -> assertEquals(days(curve).distinct().sorted(), days(curve)) }
    }

    /** The WHO has weights up to 10 years only; the child's go on, without a percentile. */
    @Test
    fun weightsGoOnAfterTheCurvesEnd() {
        val nine = dot(3300, 29.0)
        val twelve = dot(4400, 41.0)
        val dots = listOf(nine, twelve)
        val chart = growth.chart(ChartRequest(WEIGHT_FOR_AGE, listOf(GIRL), AgeRange.NINETEEN_YEARS, dots))

        assertEquals(dots, chart.dots)
        chart.curves.forEach { assertEquals(growth.lastAgeDays(WEIGHT_FOR_AGE), days(it).last()) }
        assertEquals(1, chart.percentiles.getValue(nine.key).size)
        assertEquals(emptyList<Double>(), chart.percentiles.getValue(twelve.key))
        assertTrue(chart.axis.max >= 41.0)
    }

    @Test
    fun aShorterRangeShowsOnlyItsValues() {
        val early = dot(33, 54.0)
        // Far above the curves of the first year, and not part of its axis.
        val late = dot(1500, 103.0)
        val chart = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(GIRL), AgeRange.ONE_YEAR, listOf(early, late)))
        assertEquals(listOf(early), chart.dots)
        assertEquals(setOf(early.key), chart.percentiles.keys)
        assertEquals(80.0, chart.axis.max, 0.0)

        // Without any value in the range there are still the curves.
        val empty = growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(GIRL), AgeRange.ONE_YEAR, listOf(late)))
        assertEquals(emptyList<GrowthDot>(), empty.dots)
        assertEquals(5, empty.curves.size)
    }

    @Test
    fun theLongestRangeReachesTheLastValue() {
        fun end(ageDays: Int): Int {
            val dots = listOf(dot(ageDays, 168.0))
            return growth.chart(ChartRequest(HEIGHT_FOR_AGE, listOf(GIRL), AgeRange.NINETEEN_YEARS, dots)).endMonths
        }
        assertEquals(228, end(4000))
        // Twenty and a half years.
        assertEquals(252, end(7488))
    }

    @Test
    fun theAxisHasRoundNumbersAroundAllValues() {
        assertEquals(ValueAxis(2.0, 12.0, 2.0), valueAxis(listOf(2.4, 11.3)))
        assertEquals(ValueAxis(2.0, 4.0, 1.0), valueAxis(listOf(2.4, 3.9)))
        assertEquals(ValueAxis(40.0, 200.0, 20.0), valueAxis(listOf(45.6, 190.3)))
        // Never without any height.
        assertEquals(ValueAxis(50.0, 51.0, 1.0), valueAxis(listOf(50.0)))
        // Even a typing error can be drawn.
        assertEquals(ValueAxis(0.0, 900.0, 50.0), valueAxis(listOf(3.4, 890.0)))
    }

    /** The middle and the ends come first. */
    @Test
    fun theNamesOfTheLinesNeverCoverEachOther() {
        assertEquals(listOf(0, 1, 2, 3, 4), labelsWithRoom(listOf(100f, 80f, 60f, 40f, 20f), height = 15f))
        assertEquals(listOf(0, 2, 4), labelsWithRoom(listOf(50f, 40f, 30f, 20f, 10f), height = 15f))
        assertEquals(listOf(2), labelsWithRoom(listOf(34f, 32f, 30f, 28f, 26f), height = 15f))
        assertEquals(emptyList<Int>(), labelsWithRoom(emptyList(), height = 15f))
    }

    @Test
    fun theAgeOfADotIsInTheMonthsOfTheWho() {
        assertEquals(12.0, dot(365, 70.0).months, 0.01)
        assertEquals(GrowthReference.DAYS_PER_MONTH, 1 / monthsOf(1), 1e-9)
    }

    /** Born ten weeks early (GRO-07). */
    @Test
    fun aChildBornEarlyIsDrawnByTheCorrectedAge() {
        val early = AgeBasis(birth, correctedFrom = birth.plusDays(70))
        val newestFirst = listOf(measured("b", 120, weight = 4.6), measured("a", 33, weight = 2.1))
        // The birth weight and the weight before the due date have no place on the WHO's curves.
        assertEquals(
            listOf(GrowthDot("b", birth.plusDays(120), 50, 4.6, corrected = true)),
            growthDots(child, newestFirst, WEIGHT_FOR_AGE, early),
        )
        // From a corrected age of 2 years on the actual age counts.
        val later = birth.plusDays(70).plusYears(2)
        val atTwo = MeasurementEntity("c", childId = "anna", date = later, weightKg = 12.0)
        val dot = growthDots(child, listOf(atTwo), WEIGHT_FOR_AGE, early).last()
        assertEquals(ChronoUnit.DAYS.between(birth, later).toInt(), dot.ageDays)
        assertFalse(dot.corrected)
        // Without the correction nothing changes.
        assertEquals(
            growthDots(child, newestFirst, WEIGHT_FOR_AGE),
            growthDots(child, newestFirst, WEIGHT_FOR_AGE, AgeBasis(birth)),
        )
    }
}
