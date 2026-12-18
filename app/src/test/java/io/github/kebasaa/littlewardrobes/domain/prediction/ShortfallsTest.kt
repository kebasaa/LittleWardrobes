package io.github.kebasaa.littlewardrobes.domain.prediction

import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** What is still needed in the current and the next size (PRED-04). */
class ShortfallsTest {
    private val today = LocalDate.of(2025, 11, 10)

    private fun line(sizeKey: String?, season: Season?, category: String, have: Int, want: Int) =
        LineCount(sizeKey, season, category, have, want)

    private fun prediction(vararg upcoming: UpcomingSize) = SizePrediction(
        basis = SizeBasis.Age,
        currentSize = "eu74",
        outgrownFrom = upcoming.firstOrNull()?.from,
        upcoming = upcoming.toList(),
        soonUntil = today.plusWeeks(6),
    )

    @Test
    fun addsUpEachSeasonAndCategory() {
        val lines = listOf(
            line("eu74", Season.WINTER, "outerwear", have = 0, want = 1),
            line("eu74", Season.YEAR_ROUND, "bodysuits", have = 2, want = 6),
            line("eu74", Season.YEAR_ROUND, "bodysuits", have = 1, want = 2),
            line("eu74", Season.YEAR_ROUND, "socks", have = 3, want = 5),
            line("eu80", Season.YEAR_ROUND, "bodysuits", have = 0, want = 7),
        )
        assertEquals(
            listOf(
                Shortfall(Season.YEAR_ROUND, "bodysuits", 5),
                Shortfall(Season.YEAR_ROUND, "socks", 2),
                Shortfall(Season.WINTER, "outerwear", 1),
            ),
            shortfallsIn("eu74", lines),
        )
    }

    @Test
    fun tooManyOfOneItemDoNotMakeUpForAnother() {
        val lines = listOf(
            line("eu74", Season.SUMMER, "tops", have = 9, want = 2),
            line("eu74", Season.SUMMER, "tops", have = 1, want = 3),
            line("eu74", Season.SUMMER, "trousers", have = 4, want = 4),
            line("eu74", Season.SUMMER, "hats", have = 5, want = 0),
        )
        assertEquals(listOf(Shortfall(Season.SUMMER, "tops", 2)), shortfallsIn("eu74", lines))
    }

    /** SEA-02: the lines count, whatever the four-season view is set to. */
    @Test
    fun springAndAutumnCount() {
        val lines = listOf(
            line("eu74", Season.AUTUMN, "outerwear", have = 0, want = 1),
            line("eu74", Season.SPRING, "outerwear", have = 1, want = 3),
        )
        assertEquals(
            listOf(Shortfall(Season.SPRING, "outerwear", 2), Shortfall(Season.AUTUMN, "outerwear", 1)),
            shortfallsIn("eu74", lines),
        )
    }

    @Test
    fun leavesOutEssentials() {
        assertEquals(
            emptyList<Shortfall>(),
            shortfallsIn("eu74", listOf(line(null, null, "feeding", have = 0, want = 6))),
        )
    }

    @Test
    fun givesTheCurrentAndTheNextSize() {
        val lines = listOf("eu68", "eu74", "eu80", "eu86").mapIndexed { index, size ->
            line(size, Season.YEAR_ROUND, "bodysuits", have = 0, want = index + 1)
        }
        // The next size counts also if it is far away.
        val next = UpcomingSize("eu80", today.plusYears(1))
        assertEquals(
            SizeShortfalls(
                current = listOf(Shortfall(Season.YEAR_ROUND, "bodysuits", 2)),
                next = listOf(Shortfall(Season.YEAR_ROUND, "bodysuits", 3)),
            ),
            prediction(next, UpcomingSize("eu86", today.plusYears(2))).shortfalls(lines),
        )
        assertEquals(emptyList<Shortfall>(), prediction().shortfalls(lines).next)
    }
}
