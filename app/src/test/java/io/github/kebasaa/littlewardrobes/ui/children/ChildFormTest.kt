package io.github.kebasaa.littlewardrobes.ui.children

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildFormTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val complete = ChildForm(birthDate = today, gender = Gender.BOY)

    @Test
    fun needsTheBirthDateAndTheGenderAndNothingElse() {
        assertNull(ChildForm().toDetails(today))
        assertNull(complete.copy(birthDate = null).toDetails(today))
        assertNull(complete.copy(gender = null).toDetails(today))

        val details = complete.toDetails(today)!!
        assertEquals(today, details.birthDate)
        assertNull(details.name)
        assertNull(details.birthWeightG)
        assertNull(details.birthLengthCm)
    }

    @Test
    fun anEmptyNameIsNoName() {
        assertNull(complete.copy(name = "  ").toDetails(today)?.name)
        assertEquals("Ben", complete.copy(name = " Ben ").toDetails(today)?.name)
    }

    @Test
    fun theBirthWeightAndLengthAreSaved() {
        val details = complete.copy(birth = BirthValues("3450", "50,5")).toDetails(today)
        assertEquals(3450, details?.birthWeightG)
        assertEquals(50.5, details?.birthLengthCm)
        // One without the other.
        assertNull(complete.copy(birth = BirthValues(weight = "3450")).toDetails(today)!!.birthLengthCm)
        assertNull(complete.copy(birth = BirthValues(length = "51")).toDetails(today)!!.birthWeightG)
        // A typing error is not left out without a word.
        assertNull(complete.copy(birth = BirthValues("3450", "505")).toDetails(today))
        assertNull(complete.copy(birth = BirthValues("34500", "51")).toDetails(today))
    }

    /** CHD-09: today counts as born. */
    @Test
    fun onlyADateAfterTodayIsADueDate() {
        assertFalse(complete.copy(birthDate = today.minusDays(1)).isInFuture(today))
        assertFalse(complete.isInFuture(today))
        assertTrue(complete.copy(birthDate = today.plusDays(1)).isInFuture(today))
        assertFalse(ChildForm().isInFuture(today))
        // There is no child with a date of birth in the future.
        assertNull(complete.copy(birthDate = today.plusDays(1)).toDetails(today))
    }

    @Test
    fun aDateThatNobodyCanExpectYetIsAskedAbout() {
        assertFalse(complete.copy(birthDate = today.minusYears(3)).isTooFarAhead(today))
        assertFalse(complete.copy(birthDate = today.plusDays(280)).isTooFarAhead(today))
        assertTrue(complete.copy(birthDate = today.plusYears(1)).isTooFarAhead(today))
    }

    /** So a wrong year can be chosen and asked about, but a child who is born stays born. */
    @Test
    fun onlyANewChildCanHaveADateInTheFuture() {
        assertEquals(today, latestDate(isNew = false, today = today))
        assertTrue(latestDate(isNew = true, today = today).isAfter(today.plusYears(1)))
    }

    @Test
    fun aPregnancyGetsTheDueDateTheNameAndTheGender() {
        val due = today.plusDays(60)
        assertEquals(
            PregnancyDetails(dueDate = due, names = listOf("Mia"), genders = mapOf(1 to Gender.GIRL)),
            complete.copy(birthDate = due, name = " Mia ", gender = Gender.GIRL).toPregnancyDetails(),
        )
        // Not known, whether the parents said so or left it out.
        listOf(Gender.NEUTRAL, null).forEach { gender ->
            assertEquals(
                emptyMap<Int, Gender>(),
                complete.copy(birthDate = due, gender = gender).toPregnancyDetails().genders,
            )
        }
        assertEquals(listOf<String?>(null), complete.copy(birthDate = due).toPregnancyDetails().names)
    }

    @Test
    fun theFormKnowsWhatAPregnancyLeavesOut() {
        assertFalse(complete.copy(name = "Mia").hasMoreThanAPregnancy)
        listOf(
            complete.copy(photoAssetId = "photo"),
            complete.copy(birth = BirthValues(weight = "3400")),
            complete.copy(referenceSex = ReferenceSex.GIRL),
            complete.copy(sizeSystem = SizeSystem.AGE),
            complete.copy(fourSeasons = true),
        ).forEach { assertTrue(it.toString(), it.hasMoreThanAPregnancy) }
    }

    @Test
    fun theFormSurvivesAsJson() {
        val form = complete.copy(name = "Mia", birth = BirthValues("3,45", "50"))
        assertEquals(form, Json.decodeFromString<ChildForm>(Json.encodeToString(form)))
    }
}
