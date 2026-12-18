package io.github.kebasaa.littlewardrobes.reference.sizes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The size slots the app ships, and the checks that guard them (work_plan.md B7). */
@RunWith(RobolectricTestRunner::class)
class SizeSlotsTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)

    @Test
    fun hasEverySizeFrom50To176() {
        assertEquals((50..176 step 6).map { "eu$it" }, slots.all.map { it.key })
    }

    @Test
    fun pairsTheTwoSystems() {
        fun label(key: String) = slots[key]?.ageLabel

        assertEquals("Newborn", label("eu56"))
        assertEquals("3–6 months", label("eu68"))
        assertEquals("18–24 months", label("eu92"))
        assertEquals("2–3 years", label("eu98"))
        assertEquals("15–16 years", label("eu176"))
        assertEquals(slots.all.size, slots.all.map { it.ageLabel }.toSet().size)
    }

    @Test
    fun findsTheSizeForAHeight() {
        assertEquals("eu50", slots.forHeight(42.0)?.key)
        assertEquals("eu56", slots.forHeight(56.0)?.key)
        assertEquals("eu62", slots.forHeight(56.5)?.key)
        assertEquals("eu176", slots.forHeight(176.0)?.key)
        assertNull(slots.forHeight(177.0))
    }

    @Test
    fun findsTheSizeForAnAge() {
        assertEquals("eu56", slots.forAge(0)?.key)
        assertEquals("eu62", slots.forAge(1)?.key)
        assertEquals("eu68", slots.forAge(3)?.key)
        assertEquals("eu98", slots.forAge(24)?.key)
        assertEquals("eu176", slots.forAge(191)?.key)
        assertNull(slots.forAge(192))
    }

    @Test
    fun stepsThroughTheSizes() {
        assertEquals("eu74", slots.next("eu68")?.key)
        assertEquals("eu62", slots.previous("eu68")?.key)
        assertNull(slots.previous("eu50"))
        assertNull(slots.next("eu176"))
        assertTrue("eu68" in slots)
        assertFalse("eu69" in slots)
        assertNull(slots["eu69"])
        assertThrows(IllegalArgumentException::class.java) { slots.next("eu69") }
    }

    private val header = "key,eu_size,height_from_cm,height_to_cm,age_label,age_from_months,age_to_months\n"
    private val small = "eu50,50,45,50,Small newborn,0,0\n"
    private val newborn = "eu56,56,51,56,Newborn,0,1\n"

    private fun assertRejected(message: String, rows: String) {
        val error = assertThrows(IllegalArgumentException::class.java) { SizeSlots.parse(header + rows) }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    @Test
    fun acceptsTheRowsTheBrokenOnesStartFrom() {
        assertEquals(listOf("eu50", "eu56"), SizeSlots.parse(header + small + newborn).all.map { it.key })
    }

    @Test
    fun rejectsKeysAndSizesThatDoNotMatch() {
        assertRejected("does not match size", small + "eu57,56,51,56,Newborn,0,1\n")
        assertRejected("must go up to 56 cm", small + "eu56,56,51,57,Newborn,0,1\n")
    }

    @Test
    fun rejectsGapsOverlapsAndWrongOrder() {
        assertRejected("heights do not follow on", small + "eu56,56,52,56,Newborn,0,1\n")
        assertRejected("heights do not follow on", small + "eu56,56,50,56,Newborn,0,1\n")
        assertRejected("heights do not follow on", newborn + small)
        assertRejected("heights do not follow on", small + small)
        assertRejected("heights are not increasing", "eu50,50,50,50,Small newborn,0,0\n")
        assertRejected("ages do not follow on", small + newborn + "eu62,62,57,62,1–3 months,2,3\n")
        assertRejected("ages are not increasing", small + "eu56,56,51,56,Newborn,0,0\n")
        assertRejected("ages are not increasing", "eu50,50,45,50,Small newborn,1,0\n")
    }

    @Test
    fun rejectsMissingValues() {
        assertRejected("age_label is empty", small + "eu56,56,51,56,,0,1\n")
        assertRejected("not a whole number", small + "eu56,56,51,56,Newborn,0,one\n")
    }
}
