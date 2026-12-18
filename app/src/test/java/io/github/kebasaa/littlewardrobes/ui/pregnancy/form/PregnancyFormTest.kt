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
        val oneSetAside = PregnancyDetails(babyCount = 2, names = listOf(null, "Mia"), setAside = setOf(2))
        assertEquals(listOf(1, 3), oneSetAside.babyNumbers)
        assertEquals("Mia", oneSetAside.nameOf(3))
        assertNull(oneSetAside.nameOf(2))
        assertEquals(oneSetAside, oneSetAside.toForm().details)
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
        val twins = PregnancyForm().withName(1, "Ben").withOneMore().withName(2, " Mia ")
        assertEquals(listOf("Ben", "Mia"), twins.details.names)

        val one = twins.without(2)
        assertEquals(listOf<String?>("Ben"), one.details.names)
        assertEquals(one, one.without(1))
        assertEquals(twins, one.withOneMore())

        var most = one
        repeat(20) { most = most.withOneMore() }
        assertEquals((1..PregnancyRepository.MAX_BABIES).toList(), most.babies)
    }

    @Test
    fun anyBabyCanBeSetAside() {
        val twins = PregnancyForm().withName(1, "Ben").withOneMore().withName(2, "Mia")
        val mia = twins.without(1)
        assertEquals(PregnancyDetails(names = listOf("Mia"), setAside = setOf(1)), mia.details)
        assertEquals(twins, mia.withOneMore())
        assertEquals(listOf(1, 3), twins.withOneMore().without(2).babies)
    }

    @Test
    fun theFormSurvivesAsJson() {
        val form = PregnancyForm(dueDate, DueDateBasis.OTHER, listOf(1, 3), mapOf(3 to "Mia"), "a")
        assertEquals(form, Json.decodeFromString<PregnancyForm>(Json.encodeToString(form)))
        assertEquals(PregnancyForm(), Json.decodeFromString<PregnancyForm>(Json.encodeToString(PregnancyForm())))
    }
}
