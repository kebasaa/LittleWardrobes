package io.github.kebasaa.littlewardrobes.ui.pregnancy

import android.content.res.Resources
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.ExpectedBaby
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.domain.pregnancy.GestationalAge
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.valueLines
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class PregnancyLabelTest {
    private val resources: Resources get() = RuntimeEnvironment.getApplication().resources
    private val day = LocalDate.of(2026, 11, 3)

    private fun pregnancy(vararg names: String?) = PregnancyProfile(
        PregnancyEntity("p", babyCount = names.size),
        names.mapIndexed { index, name -> ExpectedBaby(index + 1, name) },
    )

    @Test
    fun babyUntilANameIsGiven() {
        assertEquals("Baby", pregnancyLabel(resources, pregnancy(null)))
        assertEquals("Mia", pregnancyLabel(resources, pregnancy("Mia")))
        assertEquals("Baby 1 and Baby 2", pregnancyLabel(resources, pregnancy(null, null)))
        assertEquals("Baby 1 and Mia", pregnancyLabel(resources, pregnancy(null, "Mia")))
        assertEquals("Ben, Baby 2 and Mia", pregnancyLabel(resources, pregnancy("Ben", null, "Mia")))
    }

    /** An entry can have values of a baby that is no longer counted. */
    @Test
    fun aBabyThatIsNoLongerCountedKeepsItsNumber() {
        assertEquals("Baby", babyLabel(resources, pregnancy(null), 1))
        assertEquals("Baby 2", babyLabel(resources, pregnancy(null), 2))
        assertEquals("Mia", babyLabel(resources, pregnancy(null).copy(otherNames = mapOf(2 to "Mia")), 2))
    }

    /** The only one that is left is "Baby", whatever its number; the others keep theirs. */
    @Test
    fun theBabiesNeedNotBeNumberedWithoutGaps() {
        val second = pregnancy(null).copy(babies = listOf(ExpectedBaby(2)))
        assertEquals("Baby", pregnancyLabel(resources, second))
        assertEquals("Baby", babyLabel(resources, second, 2))
        assertEquals("Baby 1", babyLabel(resources, second, 1))

        val firstAndThird = pregnancy(null, null).copy(babies = listOf(ExpectedBaby(1), ExpectedBaby(3, "Mia")))
        assertEquals("Baby 1 and Mia", pregnancyLabel(resources, firstAndThird))
        val unnamed = firstAndThird.copy(babies = listOf(ExpectedBaby(1), ExpectedBaby(3)))
        assertEquals("Baby 1 and Baby 3", pregnancyLabel(resources, unnamed))
    }

    @Test
    fun weeksAndDays() {
        fun text(weeks: Int, days: Int) =
            gestationalAgeText(resources, GestationalAge(weeks, days), WeekCount.COMPLETED)

        assertEquals("24 weeks + 3 days", text(24, 3))
        assertEquals("1 week + 1 day", text(1, 1))
        assertEquals("12 weeks + 0 days", text(12, 0))
    }

    /** After 24 completed weeks, the 25th is running, also on its first day. */
    @Test
    fun theRunningWeekIsOneMore() {
        fun text(weeks: Int, days: Int) =
            gestationalAgeText(resources, GestationalAge(weeks, days), WeekCount.CURRENT)

        assertEquals("week 25 (24 + 3)", text(24, 3))
        assertEquals("week 25 (24 + 0)", text(24, 0))
        assertEquals("week 1 (0 + 0)", text(0, 0))
    }

    @Test
    fun theStatusOnlyOnceTheRecordIsClosedOrTheBabyBorn() {
        val ongoing = PregnancyEntity("p")
        assertNull(statusText(resources, ongoing))
        assertEquals("Closed record", statusText(resources, ongoing.copy(status = PregnancyStatus.CLOSED)))
        assertEquals(
            "Closed record · Nov 3, 2026",
            statusText(resources, ongoing.copy(status = PregnancyStatus.CLOSED, endDate = day)),
        )
        assertEquals(
            "Born Nov 3, 2026",
            statusText(resources, ongoing.copy(status = PregnancyStatus.BORN, endDate = day)),
        )
    }

    /** PREG-12: the numbers as they were entered, and nothing else. */
    @Test
    fun onlyTheValuesThatWereEntered() {
        val empty = PregnancyEntryDetails(day, PregnancyEntryKind.CHECKUP)
        assertEquals(emptyList<String>(), valueLines(resources, empty, pregnancy(null)))

        val details = empty.copy(
            motherWeightKg = 64.2,
            bloodPressureSystolic = 118,
            bloodPressureDiastolic = 76,
            babies = mapOf(
                2 to BabyValues(position = "head down"),
                1 to BabyValues(heartRateBpm = 152, crownRumpMm = 54.1),
            ),
        )
        assertEquals(
            listOf(
                "Mother: Weight 64.2\u00A0kg · Blood pressure 118/76\u00A0mmHg",
                "Baby 1: Heart rate 152\u00A0bpm · Crown-rump length 54.1\u00A0mm",
                "Mia: Position: head down",
            ),
            valueLines(resources, details, pregnancy(null, "Mia")),
        )
        assertEquals(
            listOf("Mother: Blood pressure –/76\u00A0mmHg"),
            valueLines(resources, empty.copy(bloodPressureDiastolic = 76), pregnancy(null)),
        )
    }
}
