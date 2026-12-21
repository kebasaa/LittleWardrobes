package io.github.kebasaa.littlewardrobes.ui.timeline.events

import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventDetails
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

class EventFormTest {
    private val birth = LocalDate.of(2026, 1, 10)
    private val today = LocalDate.of(2026, 12, 18)
    private val march = LocalDate.of(2026, 3, 10)
    private val april = LocalDate.of(2026, 4, 12)
    private val newPhoto = EventForm(chosenDate = null)

    private fun asset(id: String, takenOn: LocalDate? = null) = MediaAssetEntity(
        id,
        sha256 = id,
        mimeType = "image/jpeg",
        byteSize = 1,
        takenAt = takenOn?.atTime(9, 30),
    )

    private fun link(id: String, assetId: String) =
        LinkedMedia(asset(assetId), id, Tables.TIMELINE_EVENT, "e", MediaRole.PICTURE, caption = null, sortOrder = 0)

    private fun EventForm.with(vararg assets: MediaAssetEntity) = withMedia(assets.toList(), birth, today)

    /** TL-05: the date of the photo, until the parents choose another. */
    @Test
    fun theDateFollowsThePhoto() {
        assertEquals(today, newPhoto.date(today))
        assertEquals(today, newPhoto.with(asset("a")).date(today))
        assertEquals(march, newPhoto.with(asset("a", march)).date(today))
        assertEquals(march, newPhoto.with(asset("a"), asset("b", march)).date(today))
        assertEquals(today, newPhoto.with(asset("a", march)).withoutMedia("a").date(today))
        assertEquals(april, newPhoto.copy(chosenDate = april).with(asset("a", march)).date(today))
    }

    @Test
    fun anImpossibleDayOfAPhotoIsIgnored() {
        assertEquals(today, newPhoto.with(asset("a", birth.minusDays(1))).date(today))
        assertEquals(today, newPhoto.with(asset("a", today.plusDays(1))).date(today))
        assertEquals(birth, newPhoto.with(asset("a", birth)).date(today))
    }

    @Test
    fun photosOfSeveralDaysBecomeSeveralEntries() {
        val form = newPhoto.copy(description = " At the sea ", measurementId = "m")
            .with(asset("a", april), asset("b", march), asset("c", april))
        assertTrue(form.isOfSeveralDays)
        assertEquals(
            listOf(
                TimelineEventDetails(march, description = "At the sea") to listOf("b"),
                TimelineEventDetails(april, description = "At the sea") to listOf("a", "c"),
            ),
            form.photoEntries(today),
        )
    }

    @Test
    fun photosStayTogetherWithADateOrWithoutAllDays() {
        val ofTwoDays = newPhoto.with(asset("a", april), asset("b", march))
        val withDate = ofTwoDays.copy(chosenDate = march, measurementId = "m")
        assertFalse(withDate.isOfSeveralDays)
        assertEquals(
            listOf(TimelineEventDetails(march, measurementId = "m") to listOf("a", "b")),
            withDate.photoEntries(today),
        )
        assertFalse(ofTwoDays.with(asset("c")).isOfSeveralDays)
        assertFalse(ofTwoDays.withoutMedia("b").isOfSeveralDays)
        assertFalse(newPhoto.with(asset("a", march), asset("b", march)).isOfSeveralDays)
        assertFalse(newPhoto.isOfSeveralDays)
    }

    @Test
    fun anUntouchedFormGivesBackWhatItWasFilledWith() {
        val details = TimelineEventDetails(march, "First holiday", "By train", "m")
        assertEquals(details, details.toForm().details(today))
        assertEquals(TimelineEventDetails(march), TimelineEventDetails(march).toForm().details(today))
        assertNull(newPhoto.copy(title = "  ").details(today).title)
    }

    @Test
    fun mediaChangeOnlyWhenTheFormIsSaved() {
        val attached = listOf(link("l1", "a"), link("l2", "b"))
        val form = newPhoto.with(asset("c"), asset("d")).withoutMedia("l1").withoutMedia("d")
        assertEquals(MediaChanges(attach = listOf("c"), detach = listOf("l1")), form.mediaChanges(attached))
        assertEquals(
            listOf("l2", "c"),
            form.shownMedia(attached, listOf(asset("c"), asset("d"))).map { it.key },
        )
        assertEquals(
            listOf("l1", "l2", "c", "d"),
            form.withEarlierMedia().shownMedia(attached, listOf(asset("c"), asset("d"))).map { it.key },
        )
        // One that is there already is not attached twice, and one taken out can be added again.
        assertEquals(emptyList<String>(), newPhoto.with(asset("a")).mediaChanges(attached).attach)
        assertEquals(listOf("d"), form.with(asset("d")).mediaChanges(attached).attach - "c")
    }

    /** As it is kept while Android ends the app. */
    @Test
    fun theFormCanBeSavedAndReadAgain() {
        val form = newPhoto.with(asset("a", march)).copy(title = "A title")
        assertEquals(form, Json.decodeFromString<EventForm>(Json.encodeToString(form)))
        assertEquals(newPhoto, Json.decodeFromString<EventForm>(Json.encodeToString(newPhoto)))
    }
}
