package io.github.kebasaa.littlewardrobes.ui.growth

import io.github.kebasaa.littlewardrobes.ui.common.DateProblem
import io.github.kebasaa.littlewardrobes.ui.common.dateProblem
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GrowthFormatTest {
    private val phoneLocale: Locale = Locale.getDefault()

    @After
    fun resetLocale() = Locale.setDefault(phoneLocale)

    @Test
    fun commaAndPointAreBothTakenInAnyLocale() {
        listOf(Locale.US, Locale.GERMANY).forEach { locale ->
            Locale.setDefault(locale)
            assertEquals(68.5, parseNumber("68.5")!!, 0.0)
            assertEquals(68.5, parseNumber(" 68,5 ")!!, 0.0)
            assertEquals(68.0, parseNumber("68")!!, 0.0)
            assertEquals(68.0, parseNumber("68,")!!, 0.0)
            assertEquals(0.5, parseNumber(",5")!!, 0.0)
        }
        assertEquals(68.5, parseNumber("٦٨٫٥")!!, 0.0)
    }

    @Test
    fun anythingElseIsNoNumber() {
        listOf("", " ", ".", "1,2,3", "1.068,5", "-3", "7 kg", "1e3").forEach { assertNull(it, parseNumber(it)) }
    }

    @Test
    fun numbersAreShownInTheFormatOfThePhone() {
        Locale.setDefault(Locale.US)
        assertEquals("68.5", formatNumber(68.5))
        assertEquals("68", formatNumber(68.0))
        assertEquals("3.405", formatNumber(3.405))
        Locale.setDefault(Locale.GERMANY)
        assertEquals("68,5", formatNumber(68.5))
        assertEquals("3450", formatNumber(3450.0))
    }

    @Test
    fun onlyDigitsAndDecimalSignsCanBeTyped() {
        assertEquals("68,5", numberCharacters("68,5 cm"))
        assertEquals("12345678", numberCharacters("1234567890"))
    }

    @Test
    fun aDateIsPossibleFromTheBirthUntilToday() {
        val birth = LocalDate.of(2026, 1, 10)
        val today = LocalDate.of(2026, 12, 18)

        assertNull(dateProblem(birth, birth, today))
        assertNull(dateProblem(today, birth, today))
        assertEquals(DateProblem.BEFORE_BIRTH, dateProblem(birth.minusDays(1), birth, today))
        assertEquals(DateProblem.IN_FUTURE, dateProblem(today.plusDays(1), birth, today))
        assertNull(dateProblem(birth.minusYears(1), null, today))
    }
}
