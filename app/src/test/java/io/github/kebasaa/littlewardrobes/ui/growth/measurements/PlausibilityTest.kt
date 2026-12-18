package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlausibilityTest {
    private val day = LocalDate.of(2026, 11, 3)

    private fun before(value: Double, days: Long = 30) = DatedValue(day.minusDays(days), value)

    private fun after(value: Double, days: Long = 30) = DatedValue(day.plusDays(days), value)

    private fun doubt(quantity: Quantity, value: Double, vararg others: DatedValue): Doubt? =
        doubtAbout(quantity, value, day, others.toList())

    @Test
    fun theFirstMeasurementIsOnlyCheckedForItsUnit() {
        assertNull(doubt(Quantity.HEIGHT, 68.5))
        assertNull(doubt(Quantity.WEIGHT, 7.9))
        assertNull(doubt(Quantity.HEAD, 43.0))
        // Metres and grams.
        assertEquals(Doubt.OutOfRange, doubt(Quantity.HEIGHT, 0.685))
        assertEquals(Doubt.OutOfRange, doubt(Quantity.WEIGHT, 7900.0))
    }

    @Test
    fun aHeightMayBeUpToOneCentimetreLess() {
        assertNull(doubt(Quantity.HEIGHT, 69.1, before(70.1)))
        assertEquals(Doubt.LessThan(before(70.1)), doubt(Quantity.HEIGHT, 69.0, before(70.1)))
    }

    @Test
    fun aHeightGrowsWithTime() {
        assertNull(doubt(Quantity.HEIGHT, 72.0, before(68.0)))
        assertEquals(Doubt.MoreThan(before(68.0)), doubt(Quantity.HEIGHT, 86.0, before(68.0)))
        assertNull(doubt(Quantity.HEIGHT, 86.0, before(68.0, days = 365)))
    }

    @Test
    fun aWeightJumpIsAsked() {
        assertNull(doubt(Quantity.WEIGHT, 8.4, before(7.9)))
        assertEquals(Doubt.MoreThan(before(7.9)), doubt(Quantity.WEIGHT, 79.0, before(7.9)))
        assertEquals(Doubt.LessThan(before(7.9)), doubt(Quantity.WEIGHT, 5.9, before(7.9)))
        // What a newborn loses in the first days, and an older child with lighter clothes.
        assertNull(doubt(Quantity.WEIGHT, 3.1, before(3.4, days = 4)))
        assertNull(doubt(Quantity.WEIGHT, 29.0, before(31.0, days = 1)))
    }

    @Test
    fun anEntryForAnEarlierDayIsComparedWithBothSides() {
        assertNull(doubt(Quantity.HEIGHT, 68.0, before(66.0), after(70.0)))
        assertEquals(Doubt.MoreThan(after(70.0)), doubt(Quantity.HEIGHT, 72.0, after(70.0)))
        assertEquals(Doubt.LessThan(after(70.0)), doubt(Quantity.HEIGHT, 60.0, after(70.0)))
    }

    @Test
    fun onlyTheNearestOnesCount() {
        assertNull(doubt(Quantity.HEIGHT, 70.0, before(69.0, days = 10), before(90.0, days = 300)))
    }

    @Test
    fun theBirthWeightCountsAsAWeight() {
        val details = MeasurementDetails(day, heightCm = 50.0, weightKg = 34.0)
        val birth = day.minusDays(7)

        assertEquals(
            mapOf(Quantity.WEIGHT to Doubt.MoreThan(DatedValue(birth, 3.4))),
            doubtsAbout(details, emptyList(), birth, birthWeightG = 3400),
        )
        // A measurement without the value says nothing about it.
        val other = MeasurementEntity("m", childId = "anna", date = day.minusDays(1), heightCm = 49.5)
        assertEquals(
            emptyMap<Quantity, Doubt>(),
            doubtsAbout(details.copy(weightKg = 3.5), listOf(other), birth, birthWeightG = 3400),
        )
    }
}
