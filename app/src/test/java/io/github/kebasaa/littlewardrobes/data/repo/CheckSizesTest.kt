package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.domain.prediction.LineCount
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.domain.prediction.UpcomingSize
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val ANNA = "anna"

/** "Done when" of WP-6.3: when there is a reminder about a size, with fixed dates. */
class CheckSizesTest {
    private val today = LocalDate.of(2025, 11, 10)

    /** What the phone remembers from one morning to the next. */
    private var reported = ReportedSizes()

    /**
     * @param upcoming the sizes with the day from which they are needed.
     * @param missing how many pieces are still needed, by size.
     */
    private fun morning(
        day: LocalDate,
        vararg upcoming: Pair<String, LocalDate>,
        missing: Map<String, Int> = emptyMap(),
        basis: SizeBasis = SizeBasis.Heights(today, isBirthLength = false),
        warningWeeks: Long = 6,
    ): SizeReminder? {
        val prediction = SizePrediction(
            basis = basis,
            currentSize = "eu74",
            outgrownFrom = upcoming.firstOrNull()?.second,
            upcoming = upcoming.map { (size, from) -> UpcomingSize(size, from) },
            soonUntil = day.plusWeeks(warningWeeks),
        )
        val lines = missing.map { (size, count) ->
            LineCount(size, Season.YEAR_ROUND, "tops", have = 1, want = 1 + count)
        }
        val check = checkSizes(ANNA, prediction, lines, reported, day)
        reported = check.reported
        return check.reminder
    }

    private fun reminder(size: String, missing: Int = 0) = SizeReminder(ANNA, size, missing)

    @Test
    fun aSizeIsReportedOnceWhenItEntersTheWindow() {
        val from = today.plusDays(50)
        assertNull("in more than six weeks", morning(today.plusDays(7), "eu80" to from))
        assertEquals(reminder("eu80"), morning(today.plusDays(8), "eu80" to from))
        (9L..49L).forEach { assertNull(morning(today.plusDays(it), "eu80" to from)) }
        // In use by now; the next one is far away.
        assertNull(morning(from, "eu86" to from.plusDays(100)))
        assertEquals(reminder("eu86"), morning(from.plusDays(58), "eu86" to from.plusDays(100)))
    }

    @Test
    fun theWindowOfTheParentsCounts() {
        val from = today.plusWeeks(10)
        assertNull(morning(today, "eu80" to from, warningWeeks = 8))
        assertEquals(reminder("eu80"), morning(today.plusDays(1), "eu80" to from, warningWeeks = 12))
        // Another window repeats nothing.
        assertNull(morning(today.plusDays(2), "eu80" to from, warningWeeks = 2))
        assertNull(morning(today.plusDays(3), "eu80" to from, warningWeeks = 12))
    }

    /** It is remembered by size: the size leaves the window and comes back. */
    @Test
    fun aNewMeasurementThatMovesTheDayRepeatsNothing() {
        assertEquals(reminder("eu80"), morning(today, "eu80" to today.plusWeeks(6)))
        val later = today.plusWeeks(9)
        assertNull(morning(today.plusDays(1), "eu80" to later))
        assertNull(morning(today.plusDays(40), "eu80" to later))
    }

    @Test
    fun aSizeThatIsMoreThanFourMonthsAwayIsReportedAgainWhenItsTimeComes() {
        val missing = mapOf("eu80" to 2)
        assertEquals(reminder("eu80", 2), morning(today, "eu80" to today.plusWeeks(5), missing = missing))
        val later = today.plusMonths(5)
        assertNull(morning(today.plusDays(1), "eu80" to later, missing = missing))
        assertEquals(reminder("eu80", 2), morning(later.minusWeeks(6), "eu80" to later, missing = missing))
        assertNull(morning(later.minusWeeks(5), "eu80" to later, missing = missing))
    }

    /** After a smaller one was recorded or set. */
    @Test
    fun aSizeThatWasInUseAlreadyIsNotRepeatedSoon() {
        assertEquals(reminder("eu80"), morning(today, "eu80" to today.plusWeeks(5)))
        val inUse = today.plusWeeks(5)
        assertNull(morning(inUse, "eu86" to inUse.plusMonths(5)))
        assertNull(morning(inUse.plusDays(1), "eu80" to inUse.plusWeeks(4)))
    }

    @Test
    fun piecesThatAreStillNeededArePartOfTheReminder() {
        val from = today.plusWeeks(6)
        assertEquals(reminder("eu80", 3), morning(today, "eu80" to from, missing = mapOf("eu80" to 3)))
        // Other counts later are no news.
        listOf(2, 0, 5).forEachIndexed { index, missing ->
            val day = today.plusDays(index + 1L)
            assertNull(morning(day, "eu80" to from, missing = mapOf("eu80" to missing)))
        }
    }

    @Test
    fun piecesThatAreNeededOnlyLaterAreReportedOnce() {
        val from = today.plusWeeks(6)
        assertEquals(reminder("eu80"), morning(today, "eu80" to from))
        assertEquals(
            reminder("eu80", 1),
            morning(today.plusDays(1), "eu80" to from, missing = mapOf("eu80" to 1)),
        )
        assertNull(morning(today.plusDays(2), "eu80" to from, missing = mapOf("eu80" to 4)))
        assertNull(morning(today.plusDays(3), "eu80" to from))
        assertNull(morning(today.plusDays(4), "eu80" to from, missing = mapOf("eu80" to 1)))
    }

    /** Neither the size in use now nor one that is far away. */
    @Test
    fun piecesInOtherSizesAreNotReported() {
        val missing = mapOf("eu74" to 3, "eu86" to 5)
        val sizes = arrayOf("eu80" to today.plusWeeks(5), "eu86" to today.plusMonths(6))
        assertEquals(reminder("eu80"), morning(today, *sizes, missing = missing))
        assertNull(morning(today.plusDays(1), *sizes, missing = missing))
    }

    @Test
    fun thereIsAtMostOneADay() {
        val from = today.plusWeeks(5)
        val missing = mapOf("eu80" to 2)
        assertEquals(reminder("eu80"), morning(today, "eu80" to from))
        assertNull("the same day", morning(today, "eu80" to from, missing = missing))
        assertEquals(reminder("eu80", 2), morning(today.plusDays(1), "eu80" to from, missing = missing))
    }

    /** A newborn. The reminder is about the size in which there is something to buy. */
    @Test
    fun twoSizesMakeOneReminder() {
        val missing = mapOf("eu62" to 4)
        val sizes = arrayOf("eu56" to today.plusDays(5), "eu62" to today.plusDays(33))
        assertEquals(reminder("eu62", 4), morning(today, *sizes, missing = missing))
        assertNull(morning(today.plusDays(1), *sizes, missing = missing))
    }

    /** The estimate says that size 80 is needed since last week, but the parents have set 74. */
    @Test
    fun afterASizeSetByTheParentsOnlyWhatIsStillAheadIsReported() {
        val basis = SizeBasis.SetByParents(today)
        val missing = mapOf("eu80" to 2)
        assertNull(morning(today, "eu80" to today.minusDays(7), missing = missing, basis = basis))
        assertNull(morning(today.plusDays(1), "eu80" to today.plusDays(1), basis = basis))
        assertEquals(reminder("eu80"), morning(today.plusDays(2), "eu80" to today.plusDays(20), basis = basis))
    }

    @Test
    fun theAgeAloneRemindsToo() {
        assertEquals(reminder("eu80"), morning(today, "eu80" to today.plusWeeks(5), basis = SizeBasis.Age))
    }

    @Test
    fun withoutANextSizeThereIsNothingToSay() {
        assertNull(morning(today, missing = mapOf("eu74" to 3)))
        assertEquals(ReportedSizes(), reported)
    }
}
