package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.EntryMediaChanges
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryFormTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val empty = EntryForm(today)

    private fun asset(id: String) = MediaAssetEntity(id, sha256 = id, mimeType = "image/jpeg", byteSize = 1)

    private fun link(id: String, assetId: String, caption: String? = null, role: MediaRole = MediaRole.PICTURE) =
        LinkedMedia(asset(assetId), id, Tables.PREGNANCY_ENTRY, "e", role, caption, sortOrder = 0)

    @Test
    fun onlyTheDateAndTheKindAreNeeded() {
        assertTrue(empty.canBeSaved(today))
        assertEquals(PregnancyEntryDetails(today, PregnancyEntryKind.CHECKUP), empty.details)
        assertFalse(empty.copy(date = today.plusDays(1)).canBeSaved(today))
    }

    @Test
    fun anUntouchedFormGivesBackWhatItWasFilledWith() {
        val details = PregnancyEntryDetails(
            date = today,
            kind = PregnancyEntryKind.ULTRASOUND,
            title = "Second scan",
            provider = "Dr Weber",
            notes = "Waving",
            motherWeightKg = 64.2,
            bloodPressureSystolic = 118,
            bloodPressureDiastolic = 76,
            fundalHeightCm = 12.5,
            babies = mapOf(2 to BabyValues(152, 1140, 54.1, 18.3, 68.0, 55.5, 7.1, "head down")),
        )
        assertEquals(details, details.toForm().details)
    }

    /** The limits only catch typing errors (B11): whatever can be meant is taken without a word. */
    @Test
    fun everyPossibleNumberIsTakenAndATypingErrorIsNot() {
        fun mother(value: PregnancyValue, text: String) = empty.copy(mother = mapOf(value to text))

        assertTrue(mother(PregnancyValue.MOTHER_WEIGHT, "64,2").canBeSaved(today))
        assertTrue(mother(PregnancyValue.MOTHER_WEIGHT, "").canBeSaved(today))
        assertTrue(mother(PregnancyValue.SYSTOLIC, "250").canBeSaved(today))
        assertFalse(mother(PregnancyValue.SYSTOLIC, "118.5").canBeSaved(today))
        assertFalse(mother(PregnancyValue.MOTHER_WEIGHT, "64200").canBeSaved(today))
        assertFalse(mother(PregnancyValue.MOTHER_WEIGHT, "6.4.2").canBeSaved(today))

        val baby = empty.withBaby(2, BabyForm(mapOf(PregnancyValue.HEART_RATE to "0")))
        assertFalse(baby.canBeSaved(today))
        assertTrue(baby.babyOf(2).values.isInvalid(PregnancyValue.HEART_RATE))
        assertFalse(baby.babyOf(1).values.hasInvalid())
    }

    @Test
    fun aBabyWithoutValuesIsLeftOut() {
        val form = empty.withBaby(1, BabyForm(mapOf(PregnancyValue.HEART_RATE to " "), position = " "))
        assertEquals(emptyMap<Int, BabyValues>(), form.details.babies)
    }

    @Test
    fun picturesAndReportsChangeOnlyWhenTheFormIsSaved() {
        val attached = listOf(link("l1", "a", "first"), link("l2", "b", "second"))
        val form = empty
            .withMedia(listOf("c", "d"), MediaRole.PICTURE)
            .withMedia(listOf("e"), MediaRole.REPORT)
            .withoutMedia("l1")
            .withoutMedia("PICTURE:d")
            .withCaption("l2", " ")
            .withCaption("PICTURE:c", "Waving ")

        assertEquals(
            EntryMediaChanges(
                attach = listOf(NewMedia("c", MediaRole.PICTURE, "Waving"), NewMedia("e", MediaRole.REPORT)),
                detach = listOf("l1"),
                captions = mapOf("l2" to null),
            ),
            form.mediaChanges(attached),
        )
        val shown = form.shownMedia(attached, listOf(asset("c"), asset("d"), asset("e")))
        assertEquals(listOf("l2", "PICTURE:c", "REPORT:e"), shown.map { it.key })
        assertEquals(listOf(MediaRole.PICTURE, MediaRole.PICTURE, MediaRole.REPORT), shown.map { it.role })
    }

    /** The same photo is a picture of the baby or a report, and can even be both. */
    @Test
    fun aFileIsNotAttachedTwiceInTheSameRole() {
        val attached = listOf(link("l1", "a"))
        val form = empty.withMedia(listOf("a"), MediaRole.PICTURE).withMedia(listOf("a"), MediaRole.REPORT)
        assertEquals(listOf(NewMedia("a", MediaRole.REPORT)), form.mediaChanges(attached).attach)

        // Taken out and chosen again, it is attached anew.
        val again = form.withoutMedia("l1")
        assertEquals(listOf("a", "a"), again.mediaChanges(attached).attach.map { it.assetId })
    }

    @Test
    fun aPictureTakenOutCanBeAddedAgain() {
        val form = empty.withMedia(listOf("a"), MediaRole.PICTURE).withoutMedia("PICTURE:a")
        assertEquals(emptyList<NewMedia>(), form.mediaChanges(emptyList()).attach)
        val again = form.withMedia(listOf("a"), MediaRole.PICTURE)
        assertEquals(listOf(NewMedia("a", MediaRole.PICTURE)), again.mediaChanges(emptyList()).attach)
    }

    /** Android may end the app while the camera is open; the form is kept as JSON. */
    @Test
    fun theFormSurvivesAsJson() {
        val form = empty
            .copy(mother = mapOf(PregnancyValue.SYSTOLIC to "118"))
            .withBaby(2, BabyForm(mapOf(PregnancyValue.FEMUR to "7."), "head up"))
            .withMedia(listOf("a"), MediaRole.REPORT)
            .withCaption("REPORT:a", "Blood test")
        assertEquals(form, Json.decodeFromString<EntryForm>(Json.encodeToString(form)))
    }
}
