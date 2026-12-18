package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.ExpectedBaby
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.children.BirthValues
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the forms of the birth and of linking make of what is typed and recorded. */
class BirthFormTest {
    private val today = LocalDate.of(2027, 4, 9)
    private val birth = LocalDate.of(2027, 4, 7)

    private fun baby(number: Int, name: String? = null) =
        ExpectedBaby(number = number, name = name, gender = Gender.NEUTRAL, photo = null)

    @Test
    fun theFormStartsWithWhatIsKnownButWithoutADate() {
        val form = BabyBirthForm(baby(2, "Mia").copy(gender = Gender.GIRL))
        assertEquals(BabyBirthForm(number = 2, name = "Mia", gender = Gender.GIRL), form)
        assertNull(form.toBirth(today))
        assertEquals(BabyBirth(birth, "Mia", Gender.GIRL), form.copy(birthDate = birth).toBirth(today))
    }

    /** After a birth that was undone. */
    @Test
    fun theWeightAndLengthKnownAlreadyAreInTheForm() {
        val form = BabyBirthForm(baby(1).copy(birthWeightG = 3400, birthLengthCm = 51.5))
        assertEquals(BirthValues(3400, 51.5), form.values)
        assertEquals(BabyBirth(birth, weightG = 3400, lengthCm = 51.5), form.copy(birthDate = birth).toBirth(today))
    }

    @Test
    fun todayCountsAsBornButTomorrowDoesNot() {
        val form = BabyBirthForm(1)
        assertEquals(BabyBirth(today), form.copy(birthDate = today).toBirth(today))
        assertNull(form.copy(birthDate = today.plusDays(1)).toBirth(today))
    }

    @Test
    fun whatIsTypedIsTidiedUpAndChecked() {
        val form = BabyBirthForm(1, birthDate = birth, name = " Mia ", values = BirthValues("3,45", "51"))
        assertEquals(BabyBirth(birth, "Mia", weightG = 3450, lengthCm = 51.0), form.toBirth(today))
        assertNull(form.copy(name = "  ").toBirth(today)?.name)
        assertNull(form.copy(values = BirthValues("3,45", "510")).toBirth(today))
    }

    @Test
    fun onlyTheBabiesThatAreSwitchedOnAreSaved() {
        val form = BirthForm(listOf(BabyBirthForm(1), BabyBirthForm(3)))
        assertEquals(1, form.firstIncomplete(today))
        assertNull(form.toBirths(today))

        val firstDone = form.changed(1) { it.copy(birthDate = birth) }
        assertEquals(3, firstDone.firstIncomplete(today))
        assertNull(firstDone.toBirths(today))

        val onlyFirst = firstDone.changed(3) { it.copy(isIncluded = false) }
        assertNull(onlyFirst.firstIncomplete(today))
        assertEquals(mapOf(1 to BabyBirth(birth)), onlyFirst.toBirths(today))

        val none = onlyFirst.changed(1) { it.copy(isIncluded = false) }
        assertTrue(none.included.isEmpty())
        assertNull(none.toBirths(today))
    }

    @Test
    fun theDraftSurvivesTheEndOfTheProcess() {
        val form = BirthForm(listOf(BabyBirthForm(2, birthDate = birth, name = "Mia", values = BirthValues("3", ""))))
        assertEquals(form, Json.decodeFromString<BirthForm>(Json.encodeToString(form)))
        val link = LinkForm("p", 2, birth)
        assertEquals(link, Json.decodeFromString<LinkForm>(Json.encodeToString(link)))
    }

    // Linking a child who already has a profile

    private val ongoing = PregnancyProfile(
        pregnancy = PregnancyEntity("ongoing", dueDate = birth.plusDays(4)),
        babies = listOf(baby(1), baby(2)),
        unborn = listOf(baby(1), baby(2)),
    )

    private val born = PregnancyProfile(
        pregnancy = PregnancyEntity("born", status = PregnancyStatus.BORN, endDate = birth),
        babies = listOf(baby(1, "Ben")),
    )

    private fun choices(vararg pregnancies: PregnancyProfile): List<Triple<String, Int, Boolean>> =
        linkChoices(pregnancies.toList(), birth).map { Triple(it.pregnancy.pregnancy.id, it.number, it.isAnotherChild) }

    @Test
    fun aChildCanBeEachOfTheBabiesOrATwin() {
        assertEquals(
            listOf(Triple("ongoing", 1, false), Triple("ongoing", 2, false), Triple("born", 2, true)),
            choices(ongoing, born),
        )
    }

    @Test
    fun onlyPregnanciesThatFitTheDateOfBirthAreOffered() {
        assertTrue(ongoing.pregnancy.canBeOf(birth))
        assertTrue(ongoing.pregnancy.copy(dueDate = null).canBeOf(birth))
        // The next pregnancy had not begun.
        assertFalse(ongoing.pregnancy.copy(dueDate = birth.plusDays(400)).canBeOf(birth))
        assertFalse(ongoing.pregnancy.copy(dueDate = birth.minusDays(200)).canBeOf(birth))

        assertTrue(born.pregnancy.copy(endDate = birth.minusDays(60)).canBeOf(birth))
        // A brother or sister.
        assertFalse(born.pregnancy.copy(endDate = birth.minusYears(2)).canBeOf(birth))
    }
}
