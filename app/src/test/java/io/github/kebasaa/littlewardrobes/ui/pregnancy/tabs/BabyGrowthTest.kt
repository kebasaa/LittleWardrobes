package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.ExpectedBaby
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.growth.charts.ValueAxis
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.PregnancyValue
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the Growth tab of a pregnancy shows of the check-ups. */
class BabyGrowthTest {
    private val dueDate = LocalDate.of(2027, 4, 7)

    /** The day on which the pregnancy is at [weeks] + [days]. */
    private fun at(weeks: Int, days: Int = 0): LocalDate = dueDate.minusDays(280L - 7 * weeks - days)

    private fun entry(id: String, date: LocalDate, vararg babies: Pair<Int, BabyValues>) =
        PregnancyEntry(
            id = id,
            details = PregnancyEntryDetails(date, PregnancyEntryKind.ULTRASOUND, babies = babies.toMap()),
            media = emptyList(),
        )

    private fun weight(date: LocalDate, grams: Int) = BabySize("entry-$date-$grams", date, grams.toDouble())

    @Test
    fun onlyTheValuesOfTheBabyThatGrowAreTaken() {
        val entries = listOf(
            entry(
                "a",
                at(12),
                1 to BabyValues(heartRateBpm = 160, crownRumpMm = 55.0),
                2 to BabyValues(crownRumpMm = 53.0),
            ),
            entry("b", at(20), 1 to BabyValues(estimatedWeightG = 330, femurLengthMm = 32.5)),
            entry("c", at(24), 1 to BabyValues(estimatedWeightG = 650)),
            entry("d", at(25)),
        )
        val expected = mapOf(
            PregnancyValue.ESTIMATED_WEIGHT to listOf(BabySize("b", at(20), 330.0), BabySize("c", at(24), 650.0)),
            PregnancyValue.CROWN_RUMP to listOf(BabySize("a", at(12), 55.0)),
            PregnancyValue.FEMUR to listOf(BabySize("b", at(20), 32.5)),
        )
        assertEquals(expected, babySizes(entries, babyNumber = 1))
        // In the order in which the choice shows them.
        assertEquals(expected.keys.toList(), babySizes(entries, babyNumber = 1).keys.toList())
        assertEquals(
            mapOf(PregnancyValue.CROWN_RUMP to listOf(BabySize("a", at(12), 53.0))),
            babySizes(entries, babyNumber = 2),
        )
        assertEquals(emptyMap<PregnancyValue, List<BabySize>>(), babySizes(entries, babyNumber = 3))
    }

    @Test
    fun theChartGoesOverWholeFourWeeks() {
        val chart = babyChart(listOf(weight(at(21), 400), weight(at(31, 3), 1_700)), dueDate)!!
        assertEquals(listOf(21.0, 31 + 3 / 7.0), chart.dots.map { it.weeks })
        assertEquals(listOf(400.0, 1_700.0), chart.dots.map { it.value })
        assertEquals(20 to 32, chart.firstWeek to chart.lastWeek)
        assertEquals(ValueAxis(min = 400.0, max = 1_800.0, step = 200.0), chart.axis)
    }

    @Test
    fun oneValueHasAChartToo() {
        val chart = babyChart(listOf(weight(at(20), 330)), dueDate)!!
        assertEquals(listOf(WeekDot(20.0, 330.0)), chart.dots)
        assertEquals(20 to 28, chart.firstWeek to chart.lastWeek)
    }

    /** Two entries on one day: the later one counts, and the chart needs one value for each day. */
    @Test
    fun thereIsOneDotForADay() {
        val chart = babyChart(listOf(weight(at(20), 330), weight(at(20), 340)), dueDate)!!
        assertEquals(listOf(WeekDot(20.0, 340.0)), chart.dots)
    }

    @Test
    fun withoutAWeekThereIsNoChart() {
        assertNull(babyChart(listOf(weight(at(20), 330)), dueDate = null))
        assertNull(babyChart(emptyList(), dueDate))
        // A due date that is far off.
        assertNull(babyChart(listOf(weight(at(20), 330)), dueDate.plusYears(1)))
    }

    @Test
    fun aBabyThatIsNoLongerCountedIsNotShown() {
        val profile = PregnancyProfile(
            PregnancyEntity("p"),
            listOf(2, 3).map { ExpectedBaby(it) },
        )
        assertEquals(listOf(2, 3, 2), listOf(null, 3, 1).map { shownBaby(profile, it) })
    }
}
