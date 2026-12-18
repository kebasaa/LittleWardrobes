package io.github.kebasaa.littlewardrobes.reference.milestones

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The milestones the app ships and their strings (work_plan.md B6). Loading them runs every check
 * of the loader.
 */
@RunWith(RobolectricTestRunner::class)
class MilestoneCatalogueTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val catalogue = MilestoneCatalogueLoader.load(context.assets)
    private val names = MilestoneNames(context)
    private val sources by lazy {
        context.assets.open("reference/milestones/SOURCES.md").bufferedReader().use { it.readText() }
    }

    @Test
    fun coversAllDomains() {
        assertTrue(catalogue.milestones.size >= 40)
        MilestoneDomain.entries.forEach { domain ->
            assertTrue("$domain", catalogue.milestonesIn(domain).size >= 5)
        }
    }

    /** The milestones of MS-01 and of the WHO study. Their keys are in the parents' records for good. */
    @Test
    fun hasTheMilestonesOfTheRequirements() {
        val expected = listOf(
            "gross.head_lift", "gross.roll_tummy_to_back", "gross.roll_back_to_tummy", "gross.first_steps",
            "gross.sit_alone", "gross.stand_holding", "gross.crawl", "gross.walk_holding", "gross.stand_alone",
            "gross.walk_alone", "fine.reach_grasp", "fine.pincer_grip", "language.coo", "language.babble",
            "language.first_word", "language.two_words", "language.first_sentence", "social.first_smile",
            "social.laugh", "social.wave", "social.point_to_ask", "social.point_to_show",
            "cognitive.find_hidden", "cognitive.drink_cup",
        )
        assertEquals(emptyList<String>(), expected.filter { catalogue.milestone(it) == null })
    }

    @Test
    fun everyMilestoneHasANameAndADescription() {
        // A missing string throws and says which one it is.
        val milestoneNames = catalogue.milestones.map { names.name(it.key) }
        val descriptions = catalogue.milestones.map { names.description(it.key) }

        assertTrue((milestoneNames + descriptions).none { it.isBlank() })
        assertEquals("Names used twice", emptySet<String>(), usedTwice(milestoneNames))
        assertEquals("Descriptions used twice", emptySet<String>(), usedTwice(descriptions))
        assertThrows(IllegalArgumentException::class.java) { names.name("gross.unknown") }
    }

    @Test
    fun findsTheNamesByKey() {
        assertEquals("Walking alone", names.name("gross.walk_alone"))
        assertEquals("First smile", names.name("social.first_smile"))
    }

    /** A string left behind by a removed key or source. Strings of the screens may start with `milestone_` too. */
    @Test
    fun noMilestoneStringLacksAKey() {
        val ids = catalogue.milestones.map { it.key.replace('.', '_') }
        val sourceIds = catalogue.references.map { it.sourceId }.distinct()
        val expected = ids.map { "milestone_$it" } + ids.map { "milestone_desc_$it" } +
            sourceIds.map { "milestone_source_$it" } + sourceIds.map { "milestone_source_note_$it" }
        val ours = Regex("milestone_(gross|fine|language|social|cognitive|desc|source)_.+")
        val existing = R.string::class.java.fields.map { it.name }.filter { ours.matches(it) }

        assertTrue("No milestone strings found", existing.isNotEmpty())
        assertEquals(emptySet<String>(), existing.toSet() - expected.toSet())
    }

    /** The ages belong to the references, with their source, and nothing is a deadline (REF-03, REF-05). */
    @Test
    fun theTextsNameNoAgeAndJudgeNothing() {
        val unwanted = Regex(
            "\\b(months?|weeks?|years?|age|aged|should|must|normal|abnormal|late|early|delay\\w*|overdue|behind)\\b",
            RegexOption.IGNORE_CASE,
        )
        val found = catalogue.milestones
            .flatMap { listOf(names.name(it.key), names.description(it.key)) }
            .filter { unwanted.containsMatchIn(it) }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun everySourceIsDocumentedAndCredited() {
        catalogue.references.map { it.sourceId }.distinct().forEach { source ->
            assertTrue("SOURCES.md has no $source", "`$source`" in sources)
            assertTrue(names.source(source).isNotBlank())
            assertTrue(names.sourceNote(source).isNotBlank())
        }
    }

    /** The CDC says by when most children do something and nothing else. */
    @Test
    fun cdcValuesAreOnlyMostBy() {
        val checklists = setOf(2.0, 4.0, 6.0, 9.0, 12.0, 15.0, 18.0, 24.0, 30.0, 36.0, 48.0, 60.0)
        val cdc = catalogue.references.filter { it.sourceId == "cdc_ltsae_2022" }

        assertTrue(cdc.isNotEmpty())
        cdc.forEach { reference ->
            reference as MilestoneReference.MostBy
            assertTrue("$reference", reference.months in checklists)
            assertEquals(0.75, reference.share, 0.0)
            assertTrue("${reference.milestoneKey} is not in SOURCES.md", "| `${reference.milestoneKey}` |" in sources)
        }
        assertEquals(
            listOf(MilestoneReference.MostBy("social.wave", "cdc_ltsae_2022", MilestoneSex.ALL, 12.0, 0.75)),
            catalogue.references("social.wave", ReferenceSex.GIRL).filter { it.sourceId == "cdc_ltsae_2022" },
        )
    }

    /** The six windows of the WHO study, from the 1st to the 99th percentile. */
    @Test
    fun whoValuesAreWindows() {
        val who = catalogue.references.filter { it.sourceId == "who_mgrs_2006" }
        val windows = who.associate { reference ->
            reference as MilestoneReference.Window
            assertEquals(MilestoneSex.ALL, reference.sex)
            assertEquals(1 to 99, reference.lowestPercentile to reference.highestPercentile)
            reference.milestoneKey to listOf(reference.fromMonths, reference.medianMonths, reference.toMonths)
        }

        assertEquals(
            mapOf(
                "gross.sit_alone" to listOf(3.8, 5.9, 9.2),
                "gross.stand_holding" to listOf(4.8, 7.4, 11.4),
                "gross.crawl" to listOf(5.2, 8.3, 13.5),
                "gross.walk_holding" to listOf(5.9, 9.0, 13.7),
                "gross.stand_alone" to listOf(6.9, 10.8, 16.9),
                "gross.walk_alone" to listOf(8.2, 12.0, 17.6),
            ),
            windows,
        )
    }

    /** Three sources about the same milestone stay three references of different kinds. */
    @Test
    fun walkingAloneHasOneReferenceOfEachKind() {
        val (first, second, third) = catalogue.references("gross.walk_alone", ReferenceSex.BOTH)

        assertTrue(first is MilestoneReference.Window)
        assertTrue(second is MilestoneReference.MostBy)
        assertTrue(third is MilestoneReference.MedianOnly)
    }

    /** The paper's intervals say how exact a median is, so there is nothing to show as a range. */
    @Test
    fun ertemValuesAreOnlyMedians() {
        val ertem = catalogue.references.filter { it.sourceId == "ertem_2018" }

        assertTrue(ertem.isNotEmpty())
        ertem.forEach { reference ->
            reference as MilestoneReference.MedianOnly
            assertEquals(MilestoneSex.ALL, reference.sex)
            val row = "| `${reference.milestoneKey}` | ${reference.medianMonths} |"
            assertTrue("SOURCES.md has no $row", row in sources)
        }
        assertEquals(
            listOf(MilestoneReference.MedianOnly("language.first_sentence", "ertem_2018", MilestoneSex.ALL, 24.9)),
            catalogue.references("language.first_sentence", ReferenceSex.BOTH),
        )
    }

    private fun usedTwice(texts: List<String>): Set<String> =
        texts.groupBy { it }.filterValues { it.size > 1 }.keys
}
