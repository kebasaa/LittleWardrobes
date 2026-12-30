package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.GIRL
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** From measurements to the main chart, the weight by height (WP-13.2), with the WHO tables the app ships. */
@RunWith(RobolectricTestRunner::class)
class WeightForHeightChartTest {
    private val growth =
        GrowthReferenceLoader.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private val birth = LocalDate.of(2020, 1, 10)

    private val child = ChildEntity(id = "anna", birthDate = birth, birthWeightG = 3400, birthLengthCm = 50.5)

    private fun measured(id: String, ageDays: Long, height: Double? = null, weight: Double? = null) =
        MeasurementEntity(id, childId = "anna", date = birth.plusDays(ageDays), heightCm = height, weightKg = weight)

    /** The chart of a girl without birth values. [rows] are the oldest first. */
    private fun chart(vararg rows: MeasurementEntity, basis: AgeBasis? = null): WeightForHeightChart {
        val dots = weightForHeightDots(child.copy(birthWeightG = null), rows.reversed(), basis)
        return growth.weightForHeightChart(WeightForHeightRequest(listOf(GIRL), dots))
    }

    private fun heights(curve: HeightCurve): List<Double> = curve.points.map { it.heightCm }

    @Test
    fun theMainChartIsTheFirst() {
        assertEquals(
            listOf(ChartTab.MAIN, ChartTab.HEIGHT, ChartTab.WEIGHT, ChartTab.HEAD, ChartTab.FOOT),
            ChartTab.of(Quantity.entries.toSet()),
        )
        assertEquals(listOf(ChartTab.MAIN, ChartTab.WEIGHT), ChartTab.of(setOf(Quantity.WEIGHT)))
    }

    /** Never the height of one day with the weight of another. */
    @Test
    fun onlyValuesOfOneMeasurementAreAPair() {
        val newestFirst = listOf(
            measured("both", 205, height = 68.5, weight = 7.9),
            measured("weight", 121, weight = 6.4),
            measured("height", 120, height = 62.0),
            measured("none", 50),
            measured("before", -3, height = 49.0, weight = 3.0),
        )
        val dots = weightForHeightDots(child, newestFirst)
        assertEquals(listOf(null, "both"), dots.map { it.measurementId })
        assertEquals(listOf(50.5, 68.5), dots.map { it.heightCm })
        assertEquals(listOf(3.4, 7.9), dots.map { it.value })
        assertEquals(listOf(0, 205), dots.map { it.ageDays })

        // The birth only with both of its values.
        assertEquals(listOf("both"), weightForHeightDots(child.copy(birthLengthCm = null), newestFirst).map { it.key })
        assertEquals(listOf("both"), weightForHeightDots(child.copy(birthWeightG = null), newestFirst).map { it.key })
        assertEquals(emptyList<GrowthDot>(), weightForHeightDots(child.copy(birthDate = null), newestFirst))
    }

    /** The dots stay in the order of the dates, whatever the heights are. */
    @Test
    fun aShorterHeightLaterStaysLater() {
        val chart = chart(
            measured("a", 700, height = 86.0, weight = 12.0),
            measured("b", 720, height = 85.5, weight = 12.1),
            measured("c", 725, height = 86.0, weight = 12.3),
        )
        assertEquals(listOf("a", "b", "c"), chart.dots.map { it.key })
        assertEquals(listOf(86.0, 85.5, 86.0), chart.dots.map { chart.place(it).x })
        assertEquals(listOf(12.0, 12.1, 12.3), chart.dots.map { chart.place(it).value })
    }

    @Test
    fun theTableChangesAtTwoYears() {
        val lying = measured("lying", 730, height = 86.0, weight = 12.0)
        val standing = measured("standing", 731, height = 86.0, weight = 12.0)
        val percentiles = chart(lying, standing).percentiles
        val expected = growth.weightForHeight
        assertEquals(
            listOf(expected.percentile(HeightTable.LENGTH, GIRL, 86.0, 12.0)!!),
            percentiles.getValue("lying"),
        )
        assertEquals(
            listOf(expected.percentile(HeightTable.HEIGHT, GIRL, 86.0, 12.0)!!),
            percentiles.getValue("standing"),
        )
    }

    @Test
    fun aBabySeesTheCurvesForLying() {
        val chart = chart(measured("a", 33, height = 54.0, weight = 4.3))
        assertEquals(ValueAxis(min = 45.0, max = 75.0, step = 5.0), chart.bottom)
        assertEquals(listOf(3.0, 15.0, 50.0, 85.0, 97.0), chart.curves.map { it.percentile })
        assertFalse(chart.hasStep)
        chart.curves.forEach { curve ->
            assertEquals(45.0, heights(curve).first(), 0.0)
            assertEquals(75.0, heights(curve).last(), 0.0)
            curve.points.forEach {
                val exact = growth.weightForHeight
                    .weightAtPercentile(HeightTable.LENGTH, GIRL, it.heightCm, curve.percentile)
                assertEquals(exact!!, it.weightKg, 1e-9)
            }
        }
    }

    /** Both tables are drawn as published: the step between them is from one millimetre to the next. */
    @Test
    fun theStepBetweenTheTablesIsKept() {
        val chart = chart(
            measured("a", 300, height = 71.0, weight = 8.5),
            measured("b", 1500, height = 102.0, weight = 16.0),
        )
        assertTrue(chart.hasStep)
        val median = chart.curves.single { it.percentile == 50.0 }
        assertTrue(heights(median).containsAll(listOf(87.0, 87.1)))
        val weights = median.points.associate { it.heightCm to it.weightKg }
        val expected = growth.weightForHeight
        assertEquals(expected.lmsAt(HeightTable.LENGTH, GIRL, 87.0)!!.m, weights.getValue(87.0), 1e-9)
        assertEquals(expected.lmsAt(HeightTable.HEIGHT, GIRL, 87.1)!!.m, weights.getValue(87.1), 1e-9)
        // No height twice: Vico draws from the left to the right.
        chart.curves.forEach { assertEquals(heights(it).distinct().sorted(), heights(it)) }
        assertTrue("${median.points.size} points", median.points.size in 100..200)
    }

    /** So that each value is over the curves it is compared with. */
    @Test
    fun theStepGoesBetweenTheChildsOwnValues() {
        fun change(vararg rows: MeasurementEntity): Double {
            val median = chart(*rows).curves.single { it.percentile == 50.0 }
            return median.points.last { point ->
                val lying = growth.weightForHeight.lmsAt(HeightTable.LENGTH, GIRL, point.heightCm)?.m
                lying != null && abs(lying - point.weightKg) < 1e-9
            }.heightCm
        }
        val before = measured("before", 700, height = 90.0, weight = 13.0)
        assertEquals(90.0, change(before, measured("later", 1500, height = 104.0, weight = 16.0)), 0.0)
        val after = measured("after", 760, height = 83.0, weight = 11.0)
        assertEquals(82.9, change(measured("first", 300, height = 71.0, weight = 8.5), after), 1e-9)
        // A little shorter standing than lying before: in the middle.
        val shorter = measured("shorter", 760, height = 89.7, weight = 13.1)
        assertEquals(89.8, change(before, shorter), 1e-9)
    }

    /** The WHO has nothing from the 5th birthday on, nor above 120 cm. The points go on, the curves do not. */
    @Test
    fun theCurvesEndWhereTheWhoHasNone() {
        val four = measured("four", 1500, height = 104.0, weight = 16.5)
        val five = measured("five", 1827, height = 110.0, weight = 18.5)
        val seven = measured("seven", 2600, height = 123.0, weight = 23.5)
        val chart = chart(four, five, seven)
        assertEquals(listOf("four", "five", "seven"), chart.dots.map { it.key })
        assertEquals(listOf(1, 0, 0), chart.dots.map { chart.percentiles.getValue(it.key).size })
        assertEquals(135.0, chart.bottom.max, 0.0)
        chart.curves.forEach { assertEquals(110.0, heights(it).last(), 1e-9) }

        val tall = chart(four, measured("tall", 1800, height = 121.0, weight = 24.0))
        assertEquals(emptyList<Double>(), tall.percentiles.getValue("tall"))
        tall.curves.forEach { assertEquals(120.0, heights(it).last(), 0.0) }

        // With nothing to compare there are no curves at all.
        val old = chart(five, seven)
        assertFalse(old.hasCurves)
        assertEquals(2, old.dots.size)
        assertFalse(old.dots.any { it.isBeforeDueDate })
    }

    @Test
    fun aVerySmallBabyHasAPlaceButNoPercentile() {
        val chart = chart(measured("a", 0, height = 44.0, weight = 2.2), measured("b", 40, height = 50.0, weight = 3.2))
        assertEquals(emptyList<Double>(), chart.percentiles.getValue("a"))
        assertEquals(1, chart.percentiles.getValue("b").size)
        assertEquals(30.0, chart.bottom.min, 0.0)
        chart.curves.forEach { assertEquals(45.0, heights(it).first(), 0.0) }
    }

    /** Born ten weeks early (GRO-07): only the due date and the choice of the table matter. */
    @Test
    fun aChildBornEarlyIsComparedFromTheDueDateOn() {
        val early = AgeBasis(birth, correctedFrom = birth.plusDays(70))
        val chart = chart(
            measured("before", 60, height = 46.0, weight = 2.6),
            measured("after", 120, height = 54.0, weight = 4.3),
            measured("corrected", 760, height = 86.0, weight = 12.0),
            measured("actual", 820, height = 88.0, weight = 12.4),
            basis = early,
        )
        val dots = chart.dots.associateBy { it.key }
        assertEquals(listOf(60, 120, 760, 820), chart.dots.map { it.ageDays })
        assertTrue(dots.getValue("before").isBeforeDueDate)
        assertEquals(emptyList<Double>(), chart.percentiles.getValue("before"))
        assertFalse(dots.getValue("after").isBeforeDueDate)
        // The same percentile as for any child of this length and weight.
        assertEquals(
            listOf(growth.weightForHeight.percentile(HeightTable.LENGTH, GIRL, 54.0, 4.3)!!),
            chart.percentiles.getValue("after"),
        )
        // As in the height chart, the corrected age counts until 2 years: day 760 is day 690.
        assertEquals(HeightTable.LENGTH, dots.getValue("corrected").heightTable)
        assertEquals(HeightTable.HEIGHT, dots.getValue("actual").heightTable)
    }

    @Test
    fun bothSexesHaveTheirOwnCurvesAndPercentiles() {
        val dots = weightForHeightDots(child, listOf(measured("a", 205, height = 68.5, weight = 7.9)))
        val chart = growth.weightForHeightChart(WeightForHeightRequest(listOf(BOY, GIRL), dots))
        assertEquals(List(5) { BOY } + List(5) { GIRL }, chart.lines.map { it.sex })
        assertEquals(2, chart.percentiles.getValue("a").size)
        assertEquals(2, chart.percentiles.getValue("birth").size)
        val percentiles = GrowthReference.CHART_PERCENTILES
        assertEquals(percentiles + percentiles, chart.lines.map { it.percentile })
    }

    @Test
    fun theHeightsBelowTheChartFitTheChild() {
        assertEquals(ValueAxis(45.0, 75.0, 5.0), heightAxis(listOf(50.0)))
        assertEquals(ValueAxis(45.0, 90.0, 15.0), heightAxis(listOf(50.0, 80.0)))
        assertEquals(ValueAxis(45.0, 120.0, 15.0), heightAxis(listOf(50.0, 104.0)))
        assertEquals(ValueAxis(60.0, 90.0, 5.0), heightAxis(listOf(68.5)))
        assertEquals(ValueAxis(60.0, 120.0, 15.0), heightAxis(listOf(95.0)))
        assertEquals(ValueAxis(30.0, 75.0, 15.0), heightAxis(listOf(38.0, 50.0)))
        assertEquals(ValueAxis(45.0, 195.0, 30.0), heightAxis(listOf(50.0, 181.0)))
    }
}
