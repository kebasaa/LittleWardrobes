package io.github.kebasaa.littlewardrobes.ui.inventory.components

import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The seasons on the page of the wardrobe: what is worn now comes first. */
class SeasonOrderTest {
    private fun running(month: Int, fourSeasons: Boolean, southern: Boolean = false): Season =
        runningSeason(LocalDate.of(2026, month, 1), fourSeasons, southern)

    @Test
    fun withTwoSeasonsEachIsHalfAYear() {
        val winter = Season.WINTER
        val summer = Season.SUMMER
        assertEquals(
            List(3) { winter } + List(6) { summer } + List(3) { winter },
            (1..12).map { running(it, fourSeasons = false) },
        )
    }

    @Test
    fun withFourSeasonsEachHasThreeMonths() {
        assertEquals(
            List(2) { Season.WINTER } + List(3) { Season.SPRING } + List(3) { Season.SUMMER } +
                List(3) { Season.AUTUMN } + Season.WINTER,
            (1..12).map { running(it, fourSeasons = true) },
        )
    }

    @Test
    fun southOfTheEquatorItIsHalfAYearLater() {
        assertEquals(Season.SUMMER, running(1, fourSeasons = false, southern = true))
        assertEquals(Season.WINTER, running(7, fourSeasons = false, southern = true))
        assertEquals(Season.AUTUMN, running(4, fourSeasons = true, southern = true))
        assertTrue(isSouthern("AU"))
        assertFalse(isSouthern("CH"))
        assertFalse(isSouthern(""))
    }

    @Test
    fun theRunningSeasonIsFirstThenYearRoundThenTheOthersAsTheyFollow() {
        assertEquals(
            listOf(Season.WINTER, Season.YEAR_ROUND, Season.SPRING, Season.SUMMER, Season.AUTUMN),
            seasonOrder(Season.WINTER),
        )
        assertEquals(
            listOf(Season.SUMMER, Season.YEAR_ROUND, Season.AUTUMN, Season.WINTER, Season.SPRING),
            seasonOrder(Season.SUMMER),
        )
        // Each season once, whichever it is.
        Season.entries.filter { it != Season.YEAR_ROUND }.forEach {
            assertEquals(Season.entries.toSet(), seasonOrder(it).toSet())
            assertEquals(Season.entries.size, seasonOrder(it).size)
        }
    }
}
