package io.github.kebasaa.littlewardrobes.domain.children

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.domain.pregnancy.GestationalAge
import io.github.kebasaa.littlewardrobes.domain.pregnancy.PREGNANCY_DAYS
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The corrected age of a child born early (GRO-07, work_plan.md B5). */
class CorrectedAgeTest {
    private val birth = LocalDate.of(2025, 1, 10)

    /** Ten weeks early: born at 30 + 0 weeks. */
    private val due = birth.plusWeeks(10)

    private val early = AgeBasis(birth, correctedFrom = due)

    @Test
    fun theGestationalAgeComesFromTheDueDate() {
        assertEquals(GestationalAge(30, 0), gestationAtBirth(birth, due))
        assertEquals(GestationalAge(40, 0), gestationAtBirth(birth, birth))
        assertEquals(GestationalAge(41, 3), gestationAtBirth(birth, birth.minusDays(10)))
        assertNull(gestationAtBirth(birth, null))
    }

    @Test
    fun aDueDateThatCannotBeRightIsNotUsed() {
        // A birth at 20 + 0 weeks, and one 5 weeks after the due date, are the limits.
        assertEquals(GestationalAge(20, 0), gestationAtBirth(birth, birth.plusDays(MOST_DAYS_EARLY.toLong())))
        assertNull(gestationAtBirth(birth, birth.plusDays(MOST_DAYS_EARLY + 1L)))
        assertEquals(GestationalAge(45, 0), gestationAtBirth(birth, birth.minusWeeks(5)))
        assertNull(gestationAtBirth(birth, birth.minusWeeks(5).minusDays(1)))
        assertFalse(ageBasisOf(birth, birth.plusYears(1), useCorrected = null)!!.isCorrected)
    }

    @Test
    fun bornEarlyMeansBefore37Weeks() {
        // 36 + 6
        assertEquals(GestationalAge(36, 6), gestationAtBirth(birth, birth.plusDays(22)))
        assertTrue(isBornEarly(birth, birth.plusDays(22)))
        // 37 + 0
        assertEquals(GestationalAge(37, 0), gestationAtBirth(birth, birth.plusDays(21)))
        assertFalse(isBornEarly(birth, birth.plusDays(21)))
        assertFalse(isBornEarly(birth, null))
        assertEquals(TERM_FROM_DAYS, PREGNANCY_DAYS.toInt() - 21)
    }

    @Test
    fun theSwitchIsOnUnlessTheParentsTurnItOff() {
        assertEquals(early, ageBasisOf(birth, due, useCorrected = null))
        assertEquals(early, ageBasisOf(birth, due, useCorrected = true))
        assertEquals(AgeBasis(birth), ageBasisOf(birth, due, useCorrected = false))
        // Born at term: nothing to correct, whatever the switch says.
        assertEquals(AgeBasis(birth), ageBasisOf(birth, birth.plusDays(21), useCorrected = true))
        assertEquals(AgeBasis(birth), ageBasisOf(birth, dueDate = null, useCorrected = true))
        assertNull(ageBasisOf(null, due, useCorrected = true))
    }

    @Test
    fun theCorrectedAgeIsTheActualAgeMinusTheWeeksBornEarly() {
        val date = birth.plusDays(200)
        val actual = ChronoUnit.DAYS.between(birth, date).toInt()
        val gestationDays = 30 * 7
        assertEquals(actual - (PREGNANCY_DAYS.toInt() - gestationDays), early.ageDaysOn(date))
        assertEquals(130, early.ageDaysOn(date))
        assertEquals(70, early.daysEarly)
        assertEquals(Age.Months(4), early.ageFor(date))
        assertEquals(4, early.completedMonthsOn(date))
        // Without the correction
        assertEquals(200, AgeBasis(birth).ageDaysOn(date))
        assertEquals(0, AgeBasis(birth).daysEarly)
    }

    @Test
    fun beforeTheDueDateThereIsNoAgeToCompare() {
        assertNull(early.ageDaysOn(birth))
        assertNull(early.ageDaysOn(due.minusDays(1)))
        assertTrue(early.isBeforeDueDate(due.minusDays(1)))
        assertNull(early.ageFor(due.minusDays(1)))
        assertEquals(0, early.ageDaysOn(due))
        assertFalse(early.isBeforeDueDate(due))
        assertNull("before the birth", AgeBasis(birth).ageDaysOn(birth.minusDays(1)))
    }

    @Test
    fun theCorrectedAgeCountsUntil24Months() {
        val until = due.plusMonths(CORRECTED_UNTIL_MONTHS)
        assertEquals(until, early.correctedUntil)
        val lastDay = until.minusDays(1)
        assertTrue(early.isCorrectedOn(lastDay))
        assertEquals(ChronoUnit.DAYS.between(due, lastDay).toInt(), early.ageDaysOn(lastDay))
        assertEquals(Age.Months(23), early.ageFor(lastDay))
        // From then on the actual age.
        assertFalse(early.isCorrectedOn(until))
        assertEquals(birth, early.startOn(until))
        assertEquals(ChronoUnit.DAYS.between(birth, until).toInt(), early.ageDaysOn(until))
        assertEquals(Age.Years(2), early.ageFor(until))
    }

    @Test
    fun theDueDateOfThePregnancyRecordWins() {
        val child = ChildEntity(id = "anna", birthDate = birth, dueDate = birth.plusWeeks(2))
        assertEquals(AgeBasis(birth), child.ageBasis(pregnancyDueDate = null))
        assertEquals(early, child.ageBasis(pregnancyDueDate = due))
        assertEquals(due, child.effectiveDueDate(due))
        assertEquals(early, child.copy(dueDate = due).ageBasis(pregnancyDueDate = null))
        assertEquals(AgeBasis(birth), child.copy(dueDate = due, correctedAge = false).ageBasis(null))
        assertEquals(GestationalAge(30, 0), early.gestation)
    }
}
