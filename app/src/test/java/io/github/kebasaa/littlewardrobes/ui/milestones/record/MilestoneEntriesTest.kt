package io.github.kebasaa.littlewardrobes.ui.milestones.record

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The list, the search and the texts, with the real catalogue. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class MilestoneEntriesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val catalogue = MilestoneCatalogueLoader.load(context.assets)
    private val texts = MilestoneTexts(MilestoneNames(context), unknown = "Unknown")

    private val birth = LocalDate.of(2026, 1, 10)
    private val wave = MilestoneRecordEntity.builtInKey("social.wave")
    private val joke = MilestoneDefinitionEntity("joke", MilestoneDomain.SOCIAL, "Première blague", "a pun")
    private val archived = MilestoneDefinitionEntity(
        id = "old",
        domain = MilestoneDomain.SOCIAL,
        name = "First sneeze",
        archivedAt = Instant.ofEpochMilli(0),
    )

    private fun entries(vararg records: MilestoneRecordEntity): List<MilestoneEntry> =
        milestoneEntries(catalogue, listOf(joke, archived), records.toList(), birth)

    private fun record(id: String, key: String, date: LocalDate? = null, months: Int? = null) =
        MilestoneRecordEntity(id, "anna", key, date = date, approxAgeMonths = months)

    @Test
    fun theListHasEveryMilestoneByDomain() {
        val all = entries()
        assertEquals(catalogue.milestones.size + 1, all.size)
        assertEquals(MilestoneDomain.entries.toList(), all.map { it.type.domain }.distinct())
        // Own ones come after those of the catalogue.
        assertEquals("joke", all.last { it.type.domain == MilestoneDomain.SOCIAL }.type.own?.id)
        assertTrue(all.all { it.record == null })
    }

    @Test
    fun recordingChangesTheOrderOfNothing() {
        val before = entries().map { it.type }
        assertEquals(before, entries(record("r", wave, months = 9)).map { it.type })
    }

    @Test
    fun oneRecordedTwiceHasTwoRowsTheEarlierFirst() {
        val rows = entries(record("later", wave, date = birth.plusMonths(10)), record("earlier", wave, months = 9))
            .filter { it.type.definitionKey == wave }
        assertEquals(listOf("earlier", "later"), rows.map { it.id })
    }

    @Test
    fun anArchivedOneIsThereOnlyWithItsRecords() {
        val key = MilestoneRecordEntity.customKey("old")
        assertTrue(entries().none { it.type.definitionKey == key })
        assertEquals(listOf("r"), entries(record("r", key, months = 1)).filter { it.type.isArchived }.map { it.id })
    }

    /** A newer app on the other phone, or an own milestone that is not synced yet. */
    @Test
    fun aRecordOfAnUnknownMilestoneIsNotLost() {
        val all = entries(record("r1", "builtin:social.unknown", months = 1), record("r2", "custom:none", months = 2))
        assertEquals(listOf("r1", "r2"), all.takeLast(2).map { it.id })
        all.takeLast(2).forEach {
            assertNull(it.type.domain)
            assertEquals("Unknown", texts.nameOf(it.type))
            assertNull(texts.descriptionOf(it.type))
        }
        assertNull(milestoneType("builtin:social.unknown", catalogue, emptyList()).builtIn)
        assertEquals("social.wave", milestoneType(wave, catalogue, emptyList()).builtIn?.key)
        assertEquals(joke, milestoneType("custom:joke", catalogue, listOf(joke)).own)
    }

    @Test
    fun theListCanBeNarrowedDown() {
        val all = entries(
            record("wave", wave, months = 9),
            record("smile", "builtin:social.first_smile", date = birth.plusWeeks(6)),
            record("joke", "custom:joke", date = birth.plusMonths(11)),
            record("unclear", "builtin:gross.crawl"),
        )
        assertEquals(all, all.narrowedTo(null, birth))
        assertEquals(
            listOf("joke", "wave", "smile", "unclear"),
            all.narrowedTo(MilestoneFilter.RECORDED, birth).map { it.id },
        )
        assertEquals(
            setOf(MilestoneDomain.LANGUAGE),
            all.narrowedTo(MilestoneFilter.LANGUAGE, birth).map { it.type.domain }.toSet(),
        )
        assertEquals(MilestoneDomain.entries.toSet(), MilestoneFilter.entries.mapNotNull { it.domain }.toSet())
    }

    @Test
    fun theSearchIgnoresCaseAndAccentsAndFindsOwnOnes() {
        fun found(query: String) = texts.search(entries(), query).map { texts.nameOf(it.type) }

        assertTrue("First smile" in found("FIRST smile"))
        assertEquals(listOf("Première blague"), found("premiere"))
        assertEquals(listOf("Première blague"), found("pun"))
        // In the description, which then explains the result.
        assertTrue("Pedalling" in found("tricycle"))
        assertEquals(emptyList<String>(), found("zzz"))

        val pedalling = milestoneType("builtin:gross.pedal", catalogue, emptyList())
        assertEquals(texts.descriptionOf(pedalling), texts.matchedDescription(pedalling, "tricycle"))
        assertNull(texts.matchedDescription(pedalling, "pedal"))
    }

    @Test
    fun theTimeIsInWords() {
        fun text(achieved: Achieved?) = achievedText(context.resources, achieved, birth)

        val day = birth.plusMonths(9)
        assertEquals("${formatDate(day)} · 9 months", text(Achieved.OnDate(day)))
        assertEquals("At about 1 month", text(Achieved.AtAge(1)))
        assertEquals("At about 9 months", text(Achieved.AtAge(9)))
        assertEquals("In the first month", text(Achieved.AtAge(0)))
        assertEquals("Between 9 and 11 months", text(Achieved.AtAge(9, 11)))
        assertEquals("Date not known", text(null))

        assertNull(yearsAndMonths(context.resources, 23))
        assertEquals("3 years", yearsAndMonths(context.resources, 36))
        assertEquals("3 years, 4 months", yearsAndMonths(context.resources, 40))
    }
}
