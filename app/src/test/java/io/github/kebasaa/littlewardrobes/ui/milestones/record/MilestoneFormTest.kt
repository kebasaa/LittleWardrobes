package io.github.kebasaa.littlewardrobes.ui.milestones.record

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneDetails
import io.github.kebasaa.littlewardrobes.data.repo.OwnMilestoneDetails
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaChanges
import io.github.kebasaa.littlewardrobes.ui.common.media.mediaChanges
import io.github.kebasaa.littlewardrobes.ui.common.media.shownMedia
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneFormTest {
    private val birth = LocalDate.of(2026, 1, 10)

    /** The child is 11 months old. */
    private val today = LocalDate.of(2026, 12, 18)
    private val empty = MilestoneForm(today)

    private fun age(from: String, to: String = "") = empty.copy(isAge = true, ageFrom = from, ageTo = to)

    private fun asset(id: String) = MediaAssetEntity(id, sha256 = id, mimeType = "image/jpeg", byteSize = 1)

    private fun link(id: String, assetId: String) =
        LinkedMedia(asset(assetId), id, Tables.MILESTONE_RECORD, "m", MediaRole.PICTURE, caption = null, sortOrder = 0)

    @Test
    fun aNewFormCanBeSavedAtOnce() {
        assertTrue(empty.canBeSaved(birth, today))
        assertEquals(MilestoneDetails(Achieved.OnDate(today)), empty.details)
    }

    @Test
    fun aDateBeforeTheBirthOrInTheFutureIsRefused() {
        assertFalse(empty.copy(date = birth.minusDays(1)).canBeSaved(birth, today))
        assertFalse(empty.copy(date = today.plusDays(1)).canBeSaved(birth, today))
        assertTrue(empty.copy(date = birth).canBeSaved(birth, today))
    }

    @Test
    fun anAgeOrARangeIsTaken() {
        assertEquals(Achieved.AtAge(9), age("9").achieved)
        assertEquals(Achieved.AtAge(9, 11), age("9", "11").achieved)
        assertEquals(Achieved.AtAge(0), age("0").achieved)
        // "Between 9 and 9" is "about 9".
        assertEquals(Achieved.AtAge(9), age("9", "9").achieved)
        listOf(age("9"), age("9", "11"), age("0"), age("9", "9")).forEach {
            assertTrue("$it", it.canBeSaved(birth, today))
        }
    }

    @Test
    fun anImpossibleAgeIsExplained() {
        assertEquals(AgeProblem.MISSING, age("").ageProblem(birth, today))
        assertEquals(AgeProblem.MISSING, age("", "11").ageProblem(birth, today))
        assertEquals(AgeProblem.SECOND_IS_SMALLER, age("11", "9").ageProblem(birth, today))
        assertEquals(AgeProblem.IN_FUTURE, age("12").ageProblem(birth, today))
        assertEquals(AgeProblem.IN_FUTURE, age("9", "12").ageProblem(birth, today))
        assertNull(age("12").ageProblem(birthDate = null, today = today))
        assertNull(age("11", "9").achieved)
        // An age left behind does not matter once there is a date.
        assertNull(age("11", "9").copy(isAge = false).ageProblem(birth, today))
    }

    @Test
    fun onlyDigitsCanBeTyped() {
        assertEquals("11", monthCharacters("1-1 m"))
        assertEquals("123", monthCharacters("1234"))
    }

    @Test
    fun anUntouchedFormGivesBackWhatItWasFilledWith() {
        listOf(
            MilestoneDetails(Achieved.OnDate(birth), "in the kitchen"),
            MilestoneDetails(Achieved.AtAge(9)),
            MilestoneDetails(Achieved.AtAge(9, 11), "or so"),
        ).forEach { assertEquals(it, it.toForm(today).details) }
        // Without a time, which a merge can leave, it starts like a new one.
        assertEquals(Achieved.OnDate(today), MilestoneDetails(achieved = null).toForm(today).achieved)
    }

    /** The view models keep both in the saved state. */
    @Test
    fun theFormAndTheOriginalSurviveBeingStored() {
        val form = age("9", "11").copy(note = "or so").withMedia(listOf("a"))
        assertEquals(form, Json.decodeFromString<MilestoneForm>(Json.encodeToString(form)))
        listOf(MilestoneDetails(Achieved.OnDate(birth)), MilestoneDetails(Achieved.AtAge(9, 11), "or so")).forEach {
            assertEquals(it, Json.decodeFromString<MilestoneDetails>(Json.encodeToString(it)))
        }
    }

    /** The other parent recorded it while the form was open here. */
    @Test
    fun savingOverAnotherRecordKeepsBothNotes() {
        val other = MilestoneDetails(Achieved.AtAge(9), "at the lake")
        val here = MilestoneDetails(Achieved.OnDate(today), "to grandma")
        assertEquals(here.copy(notes = "at the lake\nto grandma"), here.replacing(other))
        assertEquals(here.copy(notes = "at the lake"), here.copy(notes = null).replacing(other))
        assertEquals(here, here.replacing(other.copy(notes = null)))
        assertEquals(here, here.replacing(other.copy(notes = "to grandma")))
        assertNull(here.copy(notes = null).replacing(other.copy(notes = null)).notes)
    }

    @Test
    fun mediaChangeOnlyWhenTheFormIsSaved() {
        val attached = listOf(link("l1", "a"), link("l2", "b"))
        val form = empty.withMedia(listOf("c", "d", "b")).withoutMedia("l1").withoutMedia("d")

        assertEquals(MediaChanges(attach = listOf("c"), detach = listOf("l1")), form.mediaChanges(attached))
        assertEquals(
            listOf("l2", "c"),
            form.shownMedia(attached, listOf(asset("c"), asset("d"), asset("b"))).map { it.key },
        )
        // Added again after it was taken out.
        assertEquals(listOf("c", "d"), form.withMedia(listOf("d")).mediaChanges(attached).attach)
    }

    @Test
    fun anOwnMilestoneNeedsANameAndADomain() {
        val form = OwnMilestoneForm(name = " First joke ", domain = MilestoneDomain.SOCIAL, note = " ")
        assertEquals(OwnMilestoneDetails("First joke", MilestoneDomain.SOCIAL), form.details)
        assertNull(form.copy(name = " ").details)
        assertNull(form.copy(domain = null).details)
    }
}
