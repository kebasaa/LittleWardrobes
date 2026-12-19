package io.github.kebasaa.littlewardrobes.data.repo

import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.recordBirth
import io.github.kebasaa.littlewardrobes.ui.timeline.addTimelineEvent
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Whose profile picture a photo can become (CHD-08, PREG-14), and that it does. */
@RunWith(RobolectricTestRunner::class)
class ProfilePictureRepositoryTest {
    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()
    private val pictures = app.container.profilePictures
    private val day = LocalDate.of(2026, 3, 2)

    private fun linksOf(table: String, ownerId: String): List<String> = runBlocking {
        app.container.database.mediaLinkDao().observeByOwner(table, ownerId).first().map { it.linkId }
    }

    private fun owners(linkId: String): List<String> = runBlocking { pictures.owners(linkId).map { it.child.id } }

    private fun child(id: String): ChildEntity? = runBlocking { app.container.database.childDao().findById(id) }

    /** An entry with one photo. Returns where the photo is attached. */
    private fun addScan(pregnancyId: String, role: MediaRole = MediaRole.PICTURE): String {
        val entry = app.addPregnancyEntry(
            pregnancyId,
            PregnancyEntryDetails(day, PregnancyEntryKind.ULTRASOUND),
            listOf(NewMedia(app.addPhoto("aa"), role)),
        )
        return linksOf(Tables.PREGNANCY_ENTRY, entry).single()
    }

    @Test
    fun aPhotoOfAnyRecordBelongsToItsChild() {
        val anna = app.addChild("Anna").id
        app.addChild("Ben")
        val photo = app.addPhoto("aa")
        val measurement = app.addMeasurement(anna, day, height = 90.0, photos = listOf(photo)).id
        val milestone = app.addMilestone(anna, "gross.sit_alone", Achieved.OnDate(day), media = listOf(photo)).id
        val event = app.addTimelineEvent(anna, day, TimelineEventType.CHILD_PHOTO, media = listOf(photo)).id

        listOf(
            Tables.MEASUREMENT to measurement,
            Tables.MILESTONE_RECORD to milestone,
            Tables.TIMELINE_EVENT to event,
        ).forEach { (table, id) -> assertEquals(table, listOf(anna), owners(linksOf(table, id).single())) }
    }

    @Test
    fun theChosenPhotoIsThePicture() = runBlocking {
        val anna = app.addChild("Anna").id
        val photo = app.addPhoto("aa")
        val event = app.addTimelineEvent(anna, day, TimelineEventType.CHILD_PHOTO, media = listOf(photo)).id

        assertTrue(pictures.choose(anna, linksOf(Tables.TIMELINE_EVENT, event).single()))

        assertEquals(photo, child(anna)?.photoAssetId)
        assertEquals(photo, app.container.children.picture(anna).first()?.id)
    }

    @Test
    fun aVideoAReportAndARemovedPhotoAreNobodysPicture() = runBlocking {
        val anna = app.addChild("Anna").id
        val video = app.container.writer.add(
            app.container.tables.mediaAssets,
            MediaAssetEntity(FixedIds.mediaAsset("cc"), sha256 = "cc", mimeType = "video/mp4", byteSize = 1),
        ).id
        fun attached(assetId: String): String {
            val event = app.addTimelineEvent(anna, day, TimelineEventType.CHILD_PHOTO, media = listOf(assetId))
            return linksOf(Tables.TIMELINE_EVENT, event.id).single()
        }
        val filmed = attached(video)
        val removed = attached(app.addPhoto("bb"))
        app.container.mediaStore.detach(removed)
        val report = addScan(app.addPregnancy(), MediaRole.REPORT)

        listOf(removed, filmed, report, "unknown").forEach { link ->
            assertEquals(emptyList<String>(), owners(link))
            assertFalse(pictures.choose(anna, link))
        }
        assertNull(child(anna)?.photoAssetId)
    }

    /** Also after the birth, when the pregnancy is in the timeline of both. */
    @Test
    fun aScanOfTwinsCanBeThePictureOfEither() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia")))
        val twins = listOf(FixedIds.expectedBaby(id, 1), FixedIds.expectedBaby(id, 2))
        val scan = addScan(id)
        assertEquals(twins, owners(scan))

        app.recordBirth(id, 1 to day, 2 to day)
        assertEquals(twins, owners(scan))
        assertTrue(runBlocking { pictures.choose(twins[1], scan) })
        assertEquals(listOf(null, FixedIds.mediaAsset("aa")), twins.map { child(it)?.photoAssetId })
    }

    /** A baby that was not entered at the birth has no profile. */
    @Test
    fun afterTheBirthOnlyBabiesThatWereBornAreOffered() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2))
        val scan = addScan(id)
        app.recordBirth(id, 2 to day)

        assertEquals(listOf(FixedIds.expectedBaby(id, 2)), owners(scan))
    }

    /** A child with a profile of its own, whose pregnancy was added afterwards. */
    @Test
    fun aScanBelongsToTheChildThatWasLinked() {
        val anna = app.addChild("Anna").id
        val id = checkNotNull(runBlocking { app.container.pregnancies.createFor(anna) }).id

        assertEquals(listOf(anna), owners(addScan(id)))
    }
}
