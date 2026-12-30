package io.github.kebasaa.littlewardrobes.reference.growth

import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The checks that guard the growth tables, with made-up tables. */
class GrowthReferenceLoaderTest {
    private val days = (0..1826).map { "$it,1,50,0.04" }
    private val months = (60..62).map { "$it,1,${it + 50},0.04" }

    /** Every millimetre from 45 to 110 cm and from 65 to 120 cm. */
    private val lengths = (450..1100).map { "${it / 10.0},1,${it / 100.0},0.08" }
    private val heights = (650..1200).map { "${it / 10.0},1,${it / 100.0},0.08" }

    /** Loads tables that are all alike, made of the rows above. */
    private fun load(
        days: List<String> = this.days,
        months: List<String> = this.months,
        lengths: List<String> = this.lengths,
        heights: List<String> = this.heights,
    ) = GrowthReferenceLoader.load { file ->
        val (column, rows) = when {
            "who2007_" in file -> "age_months" to months
            "weight_for_length" in file -> "length_cm" to lengths
            "weight_for_height" in file -> "height_cm" to heights
            else -> "age_days" to days
        }
        "$column,L,M,S\n" + rows.joinToString("\n")
    }

    private fun assertRejected(message: String, load: () -> Unit) {
        val error = assertThrows(IllegalArgumentException::class.java) { load() }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    @Test
    fun readsTheTables() {
        val growth = load()
        assertEquals(50.0, growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 0, 0.0)!!, 1e-9)
        assertEquals(54.0, growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 1826, 2.0)!!, 1e-9)
        // The last month is 62, and is not over before day 62 * 30.4375 = 1887.1.
        assertEquals(1887, growth.lastAgeDays(HEIGHT_FOR_AGE))
        assertEquals(50 + 1887 / 30.4375, growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 1887, 0.0)!!, 1e-9)
    }

    @Test
    fun readsTheTablesByHeight() {
        val growth = load().weightForHeight
        assertEquals(4.5, growth.weightAtPercentile(HeightTable.LENGTH, BOY, 45.0, 50.0)!!, 1e-9)
        assertEquals(12.0, growth.weightAtPercentile(HeightTable.HEIGHT, BOY, 120.0, 50.0)!!, 1e-9)
    }

    @Test
    fun rejectsMissingHeights() {
        assertRejected("length_cm is 45.1, expected 45.0") { load(lengths = lengths.drop(1)) }
        assertRejected("height_cm is 65.2, expected 65.1") { load(heights = heights.filterIndexed { i, _ -> i != 1 }) }
        assertRejected("650 heights for LENGTH") { load(lengths = lengths.dropLast(1)) }
        assertRejected("S is not above 0") { load(heights = listOf("65,1,7.4,0") + heights.drop(1)) }
    }

    @Test
    fun rejectsMissingAges() {
        assertRejected("age_days is 1, expected 0") { load(days = days.drop(1)) }
        assertRejected("age_months is 62, expected 61") { load(months = listOf(months[0], months[2])) }
        assertRejected("Only 1826 days") { load(days = days.dropLast(1)) }
        assertRejected("Only 1 months") { load(months = months.take(1)) }
    }

    @Test
    fun rejectsImpossibleValues() {
        fun first(row: String) = listOf(row) + days.drop(1)

        assertRejected("M is not above 0") { load(days = first("0,1,0,0.04")) }
        assertRejected("S is not above 0") { load(days = first("0,1,50,-0.04")) }
        assertRejected("M is not a number") { load(days = first("0,1,fifty,0.04")) }
        assertRejected("L is not a number") { load(days = first("0,NaN,50,0.04")) }
        assertRejected("S is empty") { load(days = first("0,1,50,")) }
        assertRejected("L and S do not go together") { load(days = first("0,1,50,0.5")) }
    }
}
