package io.github.kebasaa.littlewardrobes.domain.milestones

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneSex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What is shown as typical of an age, with the real catalogue. */
@RunWith(RobolectricTestRunner::class)
class MilestonesAroundTest {
    private val catalogue =
        MilestoneCatalogueLoader.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private fun typical(ageMonths: Double, recorded: Set<String> = emptySet()): List<TypicalMilestone> =
        typicalMilestones(ageMonths, catalogue.milestones.filter { it.key !in recorded }) { key ->
            catalogue.referencesFor(key, Gender.GIRL, ReferenceSex.BOTH)
        }

    private fun keys(ageMonths: Double, recorded: Set<String> = emptySet()): List<String> =
        typical(ageMonths, recorded).map { it.milestone.key }

    @Test
    fun aWindowIsTypicalFromItsFirstToItsLastAge() {
        val window = MilestoneReference.Window("k", "s", MilestoneSex.ALL, mapOf(1 to 3.8, 50 to 5.9, 99 to 9.2))
        assertEquals(3.8..9.2, window.typicalSpan())
    }

    @Test
    fun anAgeByWhichMostDoItIsTypicalBeforeItAndNeverAfterIt() {
        fun span(months: Double) = MilestoneReference.MostBy("k", "s", MilestoneSex.ALL, months, 0.75).typicalSpan()
        assertEquals(1.0..4.0, span(4.0))
        assertEquals(9.0..12.0, span(12.0))
        assertEquals(36.0..48.0, span(48.0))
    }

    /** It would look like a target (REF-03). */
    @Test
    fun aMedianAloneIsNeverShown() {
        assertNull(MilestoneReference.MedianOnly("k", "s", MilestoneSex.ALL, 24.9).typicalSpan())
        assertTrue("language.first_sentence" !in keys(24.9))
    }

    @Test
    fun thereIsOnePerDomainInTheOrderOfTheCatalogue() {
        assertEquals(
            listOf(
                "gross.run", "fine.turn_pages", "language.point_in_book", "social.notice_feelings",
                "cognitive.use_spoon",
            ),
            keys(23.0),
        )
        val order = catalogue.milestones.map { it.key }
        (0..700).map { it / 10.0 }.forEach { age ->
            val shown = typical(age)
            assertEquals("$age", shown.size, shown.map { it.milestone.domain }.distinct().size)
            assertEquals("$age", shown.sortedBy { order.indexOf(it.milestone.key) }, shown)
        }
    }

    /** Every reference shown is one whose ages the child is in, so none is in the past. */
    @Test
    fun nothingIsShownAfterItsAges() {
        (0..700).map { it / 10.0 }.forEach { age ->
            typical(age).forEach { shown ->
                assertTrue("$age: $shown", shown.references.any { age in it.typicalSpan()!! })
            }
        }
        assertEquals(emptyList<String>(), keys(60.1))
    }

    /** The WHO's range says more than the CDC's age, and one line is enough. */
    @Test
    fun aRangeIsShownWithoutTheOtherSources() {
        val walking = typical(13.0).first()
        assertEquals("gross.walk_alone", walking.milestone.key)
        assertEquals(listOf("who_mgrs_2006"), walking.references.map { it.sourceId })
    }

    /** Some children never crawl, so it does not stay until the end of its range. */
    @Test
    fun crawlingGivesWayToOthersLongBeforeItsRangeEnds() {
        assertTrue("gross.crawl" in keys(9.0))
        assertTrue("gross.crawl" !in keys(11.0))
    }

    @Test
    fun anotherOneTakesThePlaceOfARecordedOne() {
        assertEquals("gross.kick_ball", keys(23.0, recorded = setOf("gross.run")).first())
        assertEquals(emptyList<TypicalMilestone>(), typicalMilestones(23.0, emptyList()) { emptyList() })
    }
}
