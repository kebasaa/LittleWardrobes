package io.github.kebasaa.littlewardrobes.reference.shoes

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
import org.robolectric.annotation.Config

/** The shoe sizes the app ships, and the checks that guard them (work_plan.md B10 "Shoes"). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ShoeSizesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val sizes = ShoeSizes.load(context.assets)

    @Test
    fun hasEverySizeFrom16To40() {
        assertEquals((16..40).map { "shoe_eu$it" }, sizes.all.map { it.key })
        assertEquals((16..40).toList(), sizes.all.map { it.euSize })
    }

    @Test
    fun theLengthsGoUpAndEverySizeHasItsUkAndUsSize() {
        sizes.all.zipWithNext().forEach { (smaller, larger) ->
            assertTrue(larger.key, larger.lengthMm > smaller.lengthMm)
        }
        sizes.all.forEach { size ->
            assertTrue(size.key, size.uk.isNotBlank() && size.uk.toDouble() > 0)
            assertTrue(size.key, size.us.endsWith("C") || size.us.endsWith("Y"))
        }
        // The Paris point: 2/3 cm per size.
        assertEquals(160, sizes["shoe_eu24"]?.lengthMm)
        assertEquals("7", sizes["shoe_eu24"]?.uk)
        assertEquals("7.5C", sizes["shoe_eu24"]?.us)
        // Children's sizes end with UK 13 and US 13.5C, then youth sizes start again from 1.
        assertEquals("1", sizes["shoe_eu33"]?.uk)
        assertEquals("1.5Y", sizes["shoe_eu33"]?.us)
    }

    @Test
    fun tellsShoeSizesFromClothingSizes() {
        assertTrue(ShoeSizes.isShoeSize("shoe_eu24"))
        assertTrue(ShoeSizes.isShoeSize("shoe_eu99"))
        assertFalse(ShoeSizes.isShoeSize("eu68"))
        assertTrue("shoe_eu24" in sizes)
        assertFalse("eu24" in sizes)
        assertNull(sizes["shoe_eu15"])
        assertThrows(IllegalArgumentException::class.java) { sizes.indexOf("shoe_eu41") }
    }

    /** The smallest size whose inner length is the foot plus 12 mm, or more. */
    @Test
    fun findsTheSizeForAFootLength() {
        assertEquals(12, ShoeSizes.GROWTH_ALLOWANCE_MM)
        // 148 + 12 = 160 mm, exactly EU 24.
        assertEquals("shoe_eu24", sizes.forFootLength(14.8)?.key)
        // A little more needs the next size.
        assertEquals("shoe_eu25", sizes.forFootLength(14.81)?.key)
        assertEquals("shoe_eu24", sizes.forFootLength(14.3)?.key)
        // 95 + 12 = 107 mm, exactly the smallest size, and anything shorter.
        assertEquals("shoe_eu16", sizes.forFootLength(9.5)?.key)
        assertEquals("shoe_eu16", sizes.forFootLength(6.0)?.key)
        // 255 + 12 = 267 mm, exactly the largest size; beyond it there is none.
        assertEquals("shoe_eu40", sizes.forFootLength(25.5)?.key)
        assertNull(sizes.forFootLength(25.6))
    }

    @Test
    fun hasALabelWithAllThreeSystems() {
        val size = requireNotNull(sizes["shoe_eu24"])
        assertEquals("EU 24 · UK 7 · US 7.5C", size.label(context.resources))
    }

    private val header = "key,eu_size,uk,us,length_mm\n"
    private val eu20 = "shoe_eu20,20,4,4.5C,133\n"
    private val eu21 = "shoe_eu21,21,4.5,5C,140\n"

    private fun assertRejected(message: String, rows: String) {
        val error = assertThrows(IllegalArgumentException::class.java) { ShoeSizes.parse(header + rows) }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    @Test
    fun acceptsTheRowsTheBrokenOnesStartFrom() {
        assertEquals(listOf("shoe_eu20", "shoe_eu21"), ShoeSizes.parse(header + eu20 + eu21).all.map { it.key })
    }

    @Test
    fun rejectsWrongRows() {
        assertRejected("does not match size", eu20 + "shoe_eu22,21,4.5,5C,140\n")
        assertRejected("2/3 cm per size", eu20 + "shoe_eu21,21,4.5,5C,141\n")
        assertRejected("not a UK size", eu20 + "shoe_eu21,21,four,5C,140\n")
        assertRejected("not a US size", eu20 + "shoe_eu21,21,4.5,5,140\n")
        assertRejected("does not follow on", eu20 + "shoe_eu22,22,5.5,6C,147\n")
        assertRejected("does not follow on", eu21 + eu20)
    }
}
