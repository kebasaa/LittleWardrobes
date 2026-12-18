package io.github.kebasaa.littlewardrobes.reference.milestones

import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Each check of the loader, with small files that are correct except for one mistake. All ages here
 * are made up.
 */
class MilestoneCatalogueLoaderTest {
    private val catalogue = """
        key,domain,sort_order
        language.first_word,LANGUAGE,10
        gross.walk_alone,GROSS_MOTOR,20
        gross.sit_alone,GROSS_MOTOR,10
    """.trimIndent()

    private val header = "key,source,type,sex,p1,p3,p10,p25,p50,p75,p90,p97,p99,most_by_months,most_by_share\n"
    private val window = "gross.walk_alone,study_a,WINDOW,ALL,7,,8.5,,11,,,,20,,\n"
    private val mostBy = "gross.walk_alone,list_b,MOST_BY,ALL,,,,,,,,,,17,0.75\n"
    private val median = "language.first_word,study_c,MEDIAN_ONLY,ALL,,,,,12.5,,,,,,\n"

    private fun load(catalogue: String = this.catalogue, references: String = window + mostBy + median) =
        MilestoneCatalogueLoader.parse(catalogue, header + references)

    private fun assertRejected(message: String, block: () -> Unit) {
        val error = assertThrows(IllegalArgumentException::class.java) { block() }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    /** [this] with one part changed. */
    private fun String.with(old: String, new: String): String {
        assertTrue("$old is not in $this", old in this)
        return replace(old, new)
    }

    @Test
    fun readsTheMilestonesInDisplayOrder() {
        val loaded = load()

        assertEquals(
            listOf("gross.sit_alone", "gross.walk_alone", "language.first_word"),
            loaded.milestones.map { it.key },
        )
        assertEquals(
            listOf("gross.sit_alone", "gross.walk_alone"),
            loaded.milestonesIn(MilestoneDomain.GROSS_MOTOR).map { it.key },
        )
        assertTrue(loaded.milestonesIn(MilestoneDomain.SOCIAL).isEmpty())
        assertEquals(MilestoneDomain.LANGUAGE, loaded.milestone("language.first_word")?.domain)
        assertNull(loaded.milestone("language.unknown"))
    }

    @Test
    fun keepsTheKindsOfReferenceApart() {
        val loaded = load()

        val (first, second) = loaded.references("gross.walk_alone", ReferenceSex.BOTH)
        val read = first as MilestoneReference.Window
        assertEquals(mapOf(1 to 7.0, 10 to 8.5, 50 to 11.0, 99 to 20.0), read.percentiles)
        assertEquals(1 to 7.0, read.lowestPercentile to read.fromMonths)
        assertEquals(99 to 20.0, read.highestPercentile to read.toMonths)
        assertEquals(11.0, read.medianMonths)
        assertEquals(
            MilestoneReference.MostBy("gross.walk_alone", "list_b", MilestoneSex.ALL, 17.0, 0.75),
            second,
        )
        assertEquals(
            listOf(MilestoneReference.MedianOnly("language.first_word", "study_c", MilestoneSex.ALL, 12.5)),
            loaded.references("language.first_word", ReferenceSex.BOTH),
        )
    }

    @Test
    fun aWindowMayLackTheMedian() {
        val read = load(references = window.with(",11,", ",,")).references.single()

        assertNull((read as MilestoneReference.Window).medianMonths)
    }

    @Test
    fun worksWithoutAnyReference() {
        val loaded = load(references = "")

        assertEquals(3, loaded.milestones.size)
        assertTrue(loaded.references.isEmpty())
        assertTrue(loaded.references("gross.walk_alone", ReferenceSex.BOTH).isEmpty())
        // As Git may check the file out on Windows.
        assertTrue(MilestoneCatalogueLoader.parse(catalogue, header.replace("\n", "\r\n")).references.isEmpty())
    }

    @Test
    fun givesTheValuesForTheSex() {
        val boys = mostBy.with("ALL", "BOY")
        val girls = mostBy.with("ALL", "GIRL")
        val loaded = load(references = boys + girls + window)
        fun sexes(sex: ReferenceSex) = loaded.references("gross.walk_alone", sex).map { it.sex }

        assertEquals(listOf(MilestoneSex.BOY, MilestoneSex.ALL), sexes(ReferenceSex.BOY))
        assertEquals(listOf(MilestoneSex.GIRL, MilestoneSex.ALL), sexes(ReferenceSex.GIRL))
        assertEquals(listOf(MilestoneSex.BOY, MilestoneSex.GIRL, MilestoneSex.ALL), sexes(ReferenceSex.BOTH))
    }

    @Test
    fun rejectsBrokenMilestones() {
        assertRejected("unknown domain") { load(catalogue.with(",LANGUAGE,", ",SPEECH,")) }
        assertRejected("sort_order 10 is used twice") { load(catalogue.with("GROSS_MOTOR,20", "GROSS_MOTOR,10")) }
        assertRejected("the key gross.sit_alone is used twice") {
            load(catalogue + "\ngross.sit_alone,GROSS_MOTOR,30")
        }
    }

    @Test
    fun rejectsMalformedKeys() {
        listOf("fine.sit_alone", "sit_alone", "gross.Sit", "gross.sit__alone", "gross.sit_", "gross.sit.alone", "gross.1st")
            .forEach { key ->
                assertRejected("$key is not a valid key for GROSS_MOTOR") {
                    load(catalogue.with("gross.sit_alone", key))
                }
            }
    }

    @Test
    fun rejectsReferencesThatBelongNowhere() {
        assertRejected("unknown milestone gross.walk") { load(references = window.with("walk_alone", "walk")) }
        assertRejected("not a source ID") { load(references = window.with("study_a", "Study A")) }
        assertRejected("unknown type") { load(references = window.with("WINDOW", "RANGE")) }
        assertRejected("unknown sex") { load(references = window.with("ALL", "BOTH")) }
        assertRejected("already has values of study_a for ALL") { load(references = window + window) }
        assertRejected("for ALL and for one sex") { load(references = window + window.with("ALL", "BOY")) }
    }

    @Test
    fun rejectsBrokenWindows() {
        assertRejected("not increasing") { load(references = window.with("8.5", "12")) }
        assertRejected("not increasing") { load(references = window.with("8.5", "7")) }
        assertRejected("below and one above the median") { load(references = window.with(",20,", ",,")) }
        assertRejected("below and one above the median") { load(references = window.with("ALL,7,,8.5", "ALL,,,")) }
        assertRejected("WINDOW has no most_by values") { load(references = window.with(",20,,", ",20,17,0.75")) }
    }

    @Test
    fun rejectsBrokenMostByValues() {
        assertRejected("MOST_BY has no percentiles") { load(references = mostBy.with("ALL,,", "ALL,7,")) }
        assertRejected("needs most_by_months and most_by_share") { load(references = mostBy.with("0.75", "")) }
        assertRejected("needs most_by_months and most_by_share") { load(references = mostBy.with("17", "")) }
        assertRejected("most_by_share must be") { load(references = mostBy.with("0.75", "75")) }
        assertRejected("most_by_share must be") { load(references = mostBy.with("0.75", "0.5")) }
    }

    @Test
    fun rejectsBrokenMedians() {
        assertRejected("MEDIAN_ONLY needs p50") { load(references = median.with("12.5", "")) }
        assertRejected("MEDIAN_ONLY needs p50") { load(references = median.with("ALL,,", "ALL,9,")) }
    }

    @Test
    fun rejectsWhatIsNotAnAgeInMonths() {
        assertRejected("is not a number") { load(references = median.with("12.5", "12m")) }
        assertRejected("is not a number") { load(references = median.with("12.5", "-1")) }
        assertRejected("is not a number") { load(references = median.with("12.5", "NaN")) }
        // Days instead of months.
        assertRejected("is not an age in months") { load(references = median.with("12.5", "380")) }
    }
}
