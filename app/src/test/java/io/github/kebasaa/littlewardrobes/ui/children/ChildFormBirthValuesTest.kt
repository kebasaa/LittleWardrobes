package io.github.kebasaa.littlewardrobes.ui.children

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildFormBirthValuesTest {
    private fun weight(text: String) = BirthValues(weight = text)

    private fun length(text: String) = BirthValues(length = text)

    @Test
    fun bothCanBeLeftEmpty() {
        assertTrue(BirthValues().isValid)
        assertNull(BirthValues().weightG)
        assertNull(BirthValues().lengthCm)
    }

    @Test
    fun theWeightIsInGrams() {
        assertEquals(3400, weight("3400").weightG)
        assertEquals(450, weight("450").weightG)
        assertFalse(weight("3400").isWeightInKg)
        listOf("3", "34000", "0", ",", "3.4.5").forEach { text ->
            assertNull(text, weight(text).weightG)
            assertFalse(text, weight(text).isValid)
        }
    }

    /** No baby weighs 3.45 g, and in German "3.400" is 3400. */
    @Test
    fun aWeightInKilogramsIsUnderstood() {
        mapOf("3.45" to 3450, "3,45" to 3450, "3.400" to 3400, "0,98" to 980).forEach { (text, grams) ->
            assertEquals(text, grams, weight(text).weightG)
            assertTrue(text, weight(text).isWeightInKg)
        }
        assertNull(weight("12.5").weightG)
    }

    @Test
    fun theLengthIsInCentimetresWithACommaOrAPoint() {
        mapOf("51" to 51.0, "50.5" to 50.5, "50,5" to 50.5, "49,96" to 50.0).forEach { (text, cm) ->
            assertEquals(text, cm, length(text).lengthCm!!, 0.0)
        }
        // Metres, millimetres, inches.
        listOf("0.51", "510", "19.5").forEach { text ->
            assertNull(text, length(text).lengthCm)
            assertFalse(text, length(text).isValid)
        }
    }

    @Test
    fun storedValuesComeBackUnchanged() {
        val values = BirthValues(weightG = 3450, lengthCm = 50.5)
        assertEquals(3450, values.weightG)
        assertEquals(50.5, values.lengthCm!!, 0.0)
        assertEquals(BirthValues(), BirthValues(weightG = null, lengthCm = null))
    }
}
