package io.github.kebasaa.littlewardrobes.ui.children

import io.github.kebasaa.littlewardrobes.data.db.Gender
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    }

    @Test
    fun refusesADateInTheFuture() {
        assertNull(complete.copy(birthDate = today.plusDays(1)).toDetails(today))
    }

    @Test
    fun anEmptyNameIsNoName() {
        assertNull(complete.copy(name = "  ").toDetails(today)?.name)
        assertEquals("Ben", complete.copy(name = " Ben ").toDetails(today)?.name)
    }

    @Test
    fun theBirthWeightIsInGrams() {
        assertEquals(3400, complete.copy(birthWeight = "3400").toDetails(today)?.birthWeightG)
        assertNotNull(complete.copy(birthWeight = "450").toDetails(today))
        assertNull(complete.copy(birthWeight = "3").toDetails(today))
        assertNull(complete.copy(birthWeight = "34000").toDetails(today))
    }
}
