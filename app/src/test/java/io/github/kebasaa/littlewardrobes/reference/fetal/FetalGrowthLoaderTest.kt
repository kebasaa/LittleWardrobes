package io.github.kebasaa.littlewardrobes.reference.fetal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalGrowthReference
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalMeasure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The WHO's fetal growth charts as they are in the app, and the checks that guard them. */
@RunWith(RobolectricTestRunner::class)
class FetalGrowthLoaderTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val csv = assets.open("reference/fetal/who_fetal_growth.csv").bufferedReader().use { it.readText() }

    private fun assertRejected(message: String, csv: String) {
        val error = assertThrows(IllegalArgumentException::class.java) { FetalGrowthLoader.parse(csv) }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    /** Numbers from tables 6 to 9 and 11 of the article. */
    @Test
    fun theCurvesAreThoseOfTheArticle() {
        val reference = FetalGrowthLoader.load(assets)
        fun value(measure: FetalMeasure, percentile: Double, week: Int): Double =
            reference.curve(measure, percentile)[week - FetalGrowthReference.WEEKS.first]

        assertEquals(330.0, value(FetalMeasure.WEIGHT, 50.0, week = 20), 0.0)
        assertEquals(2775.0, value(FetalMeasure.WEIGHT, 2.5, week = 40), 0.0)
        assertEquals(4515.0, value(FetalMeasure.WEIGHT, 97.5, week = 40), 0.0)
        assertEquals(23.0, value(FetalMeasure.BIPARIETAL, 2.5, week = 14), 0.0)
        assertEquals(281.0, value(FetalMeasure.HEAD, 50.0, week = 30), 0.0)
        assertEquals(391.0, value(FetalMeasure.ABDOMEN, 90.0, week = 40), 0.0)
        assertEquals(41.0, value(FetalMeasure.FEMUR, 10.0, week = 24), 0.0)
    }

    @Test
    fun everyMeasureHasAllWeeksAndPercentiles() {
        val reference = FetalGrowthLoader.load(assets)
        for (measure in FetalMeasure.entries) {
            for (percentile in FetalGrowthReference.PERCENTILES) {
                assertEquals(27, reference.curve(measure, percentile).size)
            }
        }
        assertTrue(FetalGrowthReference.PERCENTILES.containsAll(FetalGrowthReference.CHART_PERCENTILES))
    }

    @Test
    fun rejectsWhatCannotBeRight() {
        val firstWeight = "weight,14,70,73,78,83,90,98,104,109,113\n"
        assertTrue(firstWeight in csv)
        assertRejected("the weeks of WEIGHT", csv.replace(firstWeight, ""))
        assertRejected("Unknown measure", csv.replace(firstWeight, firstWeight.replace("weight", "length")))
        assertRejected("not in order", csv.replace(firstWeight, firstWeight.replace(",78,", ",87,")))
        assertRejected("Smaller than the week before", csv.replace(firstWeight, firstWeight.replace("113", "145")))
    }
}
