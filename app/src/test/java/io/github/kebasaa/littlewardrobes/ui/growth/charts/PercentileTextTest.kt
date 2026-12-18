package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class PercentileTextTest {
    private val resources = ApplicationProvider.getApplicationContext<LittleWardrobesApp>().resources

    @Test
    fun percentilesAreRoundedAndRead() {
        mapOf(
            59.7 to "around the 60th percentile",
            1.0 to "around the 1st percentile",
            2.2 to "around the 2nd percentile",
            3.4 to "around the 3rd percentile",
            11.0 to "around the 11th percentile",
            12.0 to "around the 12th percentile",
            13.0 to "around the 13th percentile",
            21.0 to "around the 21st percentile",
            52.0 to "around the 52nd percentile",
            93.0 to "around the 93rd percentile",
            99.0 to "around the 99th percentile",
        ).forEach { (percentile, text) -> assertEquals(text, percentileText(resources, percentile)) }
    }

    /** Never "0th" or "100th". */
    @Test
    fun beyondTheCurvesThereIsNoNumber() {
        listOf(0.0, 1e-9, 0.6, 0.999).forEach {
            assertEquals("below the 1st percentile", percentileText(resources, it))
        }
        listOf(99.001, 99.6, 100.0).forEach {
            assertEquals("above the 99th percentile", percentileText(resources, it))
        }
    }

    @Test
    fun withBothSexesThereAreTwo() {
        assertNull(percentilesText(resources, emptyList()))
        assertEquals("around the 60th percentile", percentilesText(resources, listOf(60.0)))
        assertEquals(
            "around the 60th percentile for boys, above the 99th percentile for girls",
            percentilesText(resources, listOf(60.0, 99.5)),
        )
    }
}
