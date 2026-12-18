package io.github.kebasaa.littlewardrobes.domain.children

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgeTest {
    private fun age(birth: String, on: String): Age? = ageOn(LocalDate.parse(birth), LocalDate.parse(on))

    private fun months(birth: String, on: String): Int =
        completedMonths(LocalDate.parse(birth), LocalDate.parse(on))

    @Test
    fun aNewbornIsCountedInDaysThenWeeks() {
        assertEquals(Age.Days(0), age("2026-03-10", "2026-03-10"))
        assertEquals(Age.Days(1), age("2026-03-10", "2026-03-11"))
        assertEquals(Age.Days(13), age("2026-03-10", "2026-03-23"))
        assertEquals(Age.Weeks(2), age("2026-03-10", "2026-03-24"))
        assertEquals(Age.Weeks(8), age("2026-03-10", "2026-05-09"))
        assertEquals(Age.Months(2), age("2026-03-10", "2026-05-10"))
    }

    @Test
    fun monthsUntilTheSecondBirthdayThenYears() {
        assertEquals(Age.Months(11), age("2024-06-15", "2025-06-14"))
        assertEquals(Age.Months(12), age("2024-06-15", "2025-06-15"))
        assertEquals(Age.Months(14), age("2024-06-15", "2025-08-20"))
        assertEquals(Age.Months(23), age("2024-06-15", "2026-06-14"))
        assertEquals(Age.Years(2), age("2024-06-15", "2026-06-15"))
        assertEquals(Age.Years(2), age("2024-06-15", "2027-06-14"))
        assertEquals(Age.Years(3), age("2024-06-15", "2027-06-15"))
    }

    @Test
    fun aShorterMonthIsCompletedOnItsLastDay() {
        assertEquals(0, months("2026-01-31", "2026-02-27"))
        assertEquals(1, months("2026-01-31", "2026-02-28"))
        assertEquals(1, months("2026-01-31", "2026-03-30"))
        assertEquals(2, months("2026-01-31", "2026-03-31"))
        assertEquals(3, months("2026-01-31", "2026-04-30"))
        assertEquals(1, months("2026-02-28", "2026-03-28"))
        assertEquals(0, months("2026-02-28", "2026-03-27"))
    }

    @Test
    fun bornOnALeapDay() {
        assertEquals(11, months("2024-02-29", "2025-02-27"))
        assertEquals(12, months("2024-02-29", "2025-02-28"))
        assertEquals(12, months("2024-02-29", "2025-03-01"))
        assertEquals(47, months("2024-02-29", "2028-02-28"))
        assertEquals(48, months("2024-02-29", "2028-02-29"))
    }

    @Test
    fun aDateBeforeTheBirthHasNoAge() {
        assertNull(age("2026-03-10", "2026-03-09"))
    }

    /** The day a child turns n months is the birth date plus n months, whatever the day. */
    @Test
    fun agreesWithPlusMonths() {
        var birth = LocalDate.of(2023, 12, 1)
        while (birth.isBefore(LocalDate.of(2025, 1, 1))) {
            for (n in 1L..36L) {
                val turns = birth.plusMonths(n)
                assertEquals("$birth + $n", n.toInt(), completedMonths(birth, turns))
                assertEquals("$birth + $n - 1 day", n.toInt() - 1, completedMonths(birth, turns.minusDays(1)))
            }
            birth = birth.plusDays(1)
        }
    }
}
