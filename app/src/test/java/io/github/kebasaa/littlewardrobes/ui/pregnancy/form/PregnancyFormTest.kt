package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PregnancyFormTest {
    private val dueDate = LocalDate.of(2027, 4, 7)

    @Test
    fun anEmptyFormIsOneBabyWithoutAnythingElse() {
        assertEquals(PregnancyDetails(names = listOf(null)), PregnancyForm().details)
    }

    @Test
    fun anUntouchedFormGivesBackWhatItWasFilledWith() {
        val details = PregnancyDetails(dueDate, DueDateBasis.OTHER, 2, listOf(null, "Mia"), "a note")
        assertEquals(details, details.toForm().details)
    }

    @Test
    fun theFirstDayOfTheLastPeriodGivesTheDueDate() {
        val form = PregnancyForm(basis = DueDateBasis.LAST_PERIOD).withLastPeriod(LocalDate.of(2026, 7, 1))
        assertEquals(dueDate, form.details.dueDate)
        assertEquals(DueDateBasis.LAST_PERIOD, form.details.dueDateBasis)
        assertEquals(LocalDate.of(2026, 7, 1), form.lastPeriod)
        assertNull(form.withLastPeriod(null).details.dueDate)
    }

    @Test
    fun theBasisSaysNothingWithoutADate() {
        assertNull(PregnancyForm(basis = DueDateBasis.ULTRASOUND).details.dueDateBasis)
    }

    @Test
    fun theNumberOfBabiesStaysPossibleAndNamesComeBack() {
        val twins = PregnancyForm().withName(1, "Ben").withBabies(1).withName(2, " Mia ")
        assertEquals(listOf("Ben", "Mia"), twins.details.names)

        val one = twins.withBabies(-1)
        assertEquals(listOf<String?>("Ben"), one.details.names)
        assertEquals(1, one.withBabies(-1).babyCount)
        assertEquals(twins, one.withBabies(1))
        assertEquals(PregnancyRepository.MAX_BABIES, one.withBabies(99).babyCount)
    }

    @Test
    fun theFormSurvivesAsJson() {
        val form = PregnancyForm(dueDate, DueDateBasis.OTHER, 2, mapOf(2 to "Mia"), "a")
        assertEquals(form, Json.decodeFromString<PregnancyForm>(Json.encodeToString(form)))
        assertEquals(PregnancyForm(), Json.decodeFromString<PregnancyForm>(Json.encodeToString(PregnancyForm())))
    }
}
