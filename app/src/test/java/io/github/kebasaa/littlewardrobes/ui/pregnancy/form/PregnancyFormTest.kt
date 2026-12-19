package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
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
        val genders = mapOf(2 to Gender.GIRL)
        val details =
            PregnancyDetails(dueDate, DueDateBasis.OTHER, 2, listOf(null, "Mia"), "a note", genders = genders)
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
    fun aGenderCanBeChosenAndTakenBack() {
        val twins = PregnancyForm().withOneMore().withGender(2, Gender.BOY)
        assertEquals(listOf(Gender.NEUTRAL, Gender.BOY), listOf(twins.genderOf(1), twins.genderOf(2)))
        assertEquals(mapOf(2 to Gender.BOY), twins.details.genders)

        // As the names: not for a baby that is not counted, but it comes back with it.
        assertEquals(emptyMap<Int, Gender>(), twins.without(2).details.genders)
        assertEquals(twins, twins.without(2).withOneMore())
        assertEquals(emptyMap<Int, Gender>(), twins.withGender(2, Gender.NEUTRAL).details.genders)
    }

    @Test
    fun theFormSurvivesAsJson() {
        val genders = mapOf(1 to Gender.GIRL)
        val form = PregnancyForm(dueDate, DueDateBasis.OTHER, listOf(1, 3), mapOf(3 to "Mia"), "a", genders)
        assertEquals(form, Json.decodeFromString<PregnancyForm>(Json.encodeToString(form)))
        assertEquals(PregnancyForm(), Json.decodeFromString<PregnancyForm>(Json.encodeToString(PregnancyForm())))
    }
}
