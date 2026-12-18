package io.github.kebasaa.littlewardrobes.domain.pregnancy

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestationalAgeTest {
    private val dueDate = LocalDate.of(2027, 4, 7)

    @Test
    fun theDueDateIsTheEndOfWeek40() {
        assertEquals(GestationalAge(40, 0), gestationalAgeOn(dueDate, dueDate))
        assertEquals(GestationalAge(39, 6), gestationalAgeOn(dueDate, dueDate.minusDays(1)))
        // 109 days before: 171 days = 24 weeks + 3 days.
        assertEquals(GestationalAge(24, 3), gestationalAgeOn(dueDate, LocalDate.of(2026, 12, 19)))
    }

    @Test
    fun theLastPeriodGivesTheDueDateAndBack() {
        val lastPeriod = LocalDate.of(2026, 7, 1)
        assertEquals(dueDate, dueDateFrom(lastPeriod))
        assertEquals(lastPeriod, lastPeriodFrom(dueDate))
        assertEquals(GestationalAge(0, 0), gestationalAgeOn(dueDateFrom(lastPeriod), lastPeriod))
        assertEquals(GestationalAge(1, 2), gestationalAgeOn(dueDateFrom(lastPeriod), lastPeriod.plusDays(9)))
    }

    /** Only the due date is stored, so a corrected one counts for every entry. */
    @Test
    fun aCorrectedDueDateChangesTheAgeOnEveryDate() {
        val scan = LocalDate.of(2026, 9, 25)
        assertEquals(GestationalAge(12, 2), gestationalAgeOn(dueDate, scan))
        assertEquals(GestationalAge(12, 6), gestationalAgeOn(dueDate.minusDays(4), scan))
        assertEquals(GestationalAge(11, 5), gestationalAgeOn(dueDate.plusDays(4), scan))
    }

    @Test
    fun withoutADueDateThereIsNoAge() {
        assertNull(gestationalAgeOn(null, dueDate))
    }

    @Test
    fun theDaysAfterTheDueDateAreCountedOnUntilWeek45() {
        assertEquals(GestationalAge(40, 5), gestationalAgeOn(dueDate, dueDate.plusDays(5)))
        assertEquals(GestationalAge(44, 6), gestationalAgeOn(dueDate, dueDate.plusDays(34)))
        assertNull(gestationalAgeOn(dueDate, dueDate.plusDays(35)))
        assertNull(gestationalAgeOn(dueDate, dueDate.plusYears(1)))
    }

    @Test
    fun beforeTheLastPeriodThereIsNoAge() {
        assertNull(gestationalAgeOn(dueDate, lastPeriodFrom(dueDate).minusDays(1)))
    }
}
