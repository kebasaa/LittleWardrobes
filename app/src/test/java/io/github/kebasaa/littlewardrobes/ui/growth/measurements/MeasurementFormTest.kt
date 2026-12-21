package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementFormTest {
    private val birth = LocalDate.of(2026, 1, 10)
    private val today = LocalDate.of(2026, 12, 18)
    private val empty = MeasurementForm(today)

    private fun asset(id: String) = MediaAssetEntity(id, sha256 = id, mimeType = "image/jpeg", byteSize = 1)

    private fun link(id: String, assetId: String) =
        LinkedMedia(asset(assetId), id, Tables.MEASUREMENT, "m", MediaRole.PICTURE, caption = null, sortOrder = 0)

    @Test
    fun oneValueIsEnough() {
        assertFalse(empty.canBeSaved(birth, today))
        assertFalse(empty.copy(note = "nothing measured").canBeSaved(birth, today))
        Quantity.entries.forEach { assertTrue(empty.withText(it, "43,5").canBeSaved(birth, today)) }
        // The foot length alone too, for the shoe size (INV-14).
        val foot = empty.withText(Quantity.FOOT, "14,8")
        assertTrue(foot.canBeSaved(birth, today))
        assertEquals(MeasurementDetails(today, footCm = 14.8), foot.details)
    }

    @Test
    fun aWrongNumberOrDateIsRefused() {
        val form = empty.copy(height = "68.5")
        assertFalse(form.copy(weight = "7.9.1").canBeSaved(birth, today))
        assertFalse(form.copy(weight = "0").canBeSaved(birth, today))
        assertTrue(form.copy(weight = "0").isInvalid(Quantity.WEIGHT))
        assertFalse(form.copy(date = today.plusDays(1)).canBeSaved(birth, today))
        assertFalse(form.copy(date = birth.minusDays(1)).canBeSaved(birth, today))
        assertTrue(form.copy(date = birth).canBeSaved(birth, today))
    }

    @Test
    fun anUnlikelyNumberCanBeSaved() {
        assertTrue(empty.copy(weight = "7900").canBeSaved(birth, today))
    }

    @Test
    fun anUntouchedFormGivesBackWhatItWasFilledWith() {
        val details = MeasurementDetails(birth, heightCm = 50.0, weightKg = 3.405, headCm = 35.5, note = "at home")
        assertEquals(details, details.toForm().details)
        val withFoot = details.copy(footCm = 8.2)
        assertEquals(withFoot, withFoot.toForm().details)
        assertEquals(MeasurementDetails(birth), MeasurementDetails(birth).toForm().details)
        assertNull(empty.copy(note = "  ").details.note)
    }

    @Test
    fun photosChangeOnlyWhenTheFormIsSaved() {
        val attached = listOf(link("l1", "a"), link("l2", "b"))
        val form = empty.withPhotos(listOf("c", "d")).withoutPhoto("l1").withoutPhoto("d")

        assertEquals(PhotoChanges(attach = listOf("c"), detach = listOf("l1")), form.photoChanges(attached))
        assertEquals(
            listOf("l2", "c"),
            form.shownPhotos(attached, listOf(asset("c"), asset("d"))).map { it.key },
        )
    }

    @Test
    fun aPhotoIsNotAttachedTwiceButCanComeBack() {
        val attached = listOf(link("l1", "a"))

        assertEquals(PhotoChanges(emptyList(), emptyList()), empty.withPhotos(listOf("a")).photoChanges(attached))
        assertEquals(
            PhotoChanges(attach = listOf("a"), detach = listOf("l1")),
            empty.withoutPhoto("l1").withPhotos(listOf("a")).photoChanges(attached),
        )
        val added = empty.withPhotos(listOf("c")).withoutPhoto("c")
        assertEquals(emptyList<String>(), added.photoChanges(emptyList()).attach)
        assertEquals(listOf("c"), added.withPhotos(listOf("c")).photoChanges(emptyList()).attach)
    }
}
