package io.github.kebasaa.littlewardrobes.data.db

import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The profile pictures (CHD-08), the galleries and the cleanup. */
@RunWith(RobolectricTestRunner::class)
class MediaDaoTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val tables get() = phone.tables
    private val pictures get() = phone.db.pictureDao()

    private val birth = LocalDate.of(2026, 1, 10)

    private suspend fun addChild(id: String = "child", pregnancyId: String? = null, birthDate: LocalDate? = birth) =
        phone.writer.add(tables.children, ChildEntity(id, birthDate = birthDate, pregnancyId = pregnancyId))

    private suspend fun addEvent(id: String, date: LocalDate, childId: String = "child") = phone.writer.add(
        tables.timelineEvents,
        TimelineEventEntity(id, childId, date, TimelineEventType.CHILD_PHOTO),
    )

    private suspend fun addUltrasound(id: String, pregnancyId: String, date: LocalDate) = phone.writer.add(
        tables.pregnancyEntries,
        PregnancyEntryEntity(id, pregnancyId, date, PregnancyEntryKind.ULTRASOUND),
    )

    /** Adds an asset with the ID [name] and attaches it. */
    private suspend fun attach(
        name: String,
        ownerTable: String,
        ownerId: String,
        mimeType: String = "image/jpeg",
        role: MediaRole = MediaRole.PICTURE,
        sortOrder: Int = 0,
    ): MediaLinkEntity {
        addAsset(name, mimeType)
        return phone.writer.add(
            tables.mediaLinks,
            MediaLinkEntity(uuidV7(), name, ownerTable, ownerId, role, "caption $name", sortOrder),
        )
    }

    private suspend fun addAsset(name: String, mimeType: String = "image/jpeg") =
        phone.writer.add(tables.mediaAssets, MediaAssetEntity(name, "sha of $name", mimeType, byteSize = 1))

    private suspend fun picture(childId: String = "child"): String? = pictures.observeByChild(childId).first()?.id

    @Test
    fun withoutAPictureThereIsNone() = runTest {
        addChild()
        addEvent("event", birth)
        assertNull(picture())
        assertNull(picture("unknown"))
        assertNull(pictures.observeByPregnancy("unknown").first())
    }

    @Test
    fun theNewestPictureOfAnyRecordIsShown() = runTest {
        addChild()
        phone.writer.add(tables.measurements, MeasurementEntity("measurement", "child", birth.plusDays(10)))
        attach("measured", Tables.MEASUREMENT, "measurement")
        assertEquals("measured", picture())

        addEvent("event", birth.plusDays(20))
        attach("photo", Tables.TIMELINE_EVENT, "event")
        assertEquals("photo", picture())

        // Recorded later, but it happened earlier: at about one month is after day 20, at 0 not.
        phone.writer.add(
            tables.milestoneRecords,
            MilestoneRecordEntity("smile", "child", "builtin:social.smile", approxAgeMonths = 0),
        )
        attach("smiling", Tables.MILESTONE_RECORD, "smile")
        assertEquals("photo", picture())
        phone.writer.update(tables.milestoneRecords, "smile") { it.copy(approxAgeMonths = 1) }
        assertEquals("smiling", picture())

        // On the same day, the one added last.
        phone.writer.update(tables.milestoneRecords, "smile") { it.copy(date = birth.plusDays(20)) }
        attach("second", Tables.TIMELINE_EVENT, "event")
        assertEquals("second", picture())
    }

    @Test
    fun aChosenPhotoComesFirst() = runTest {
        addChild()
        addEvent("event", birth)
        attach("photo", Tables.TIMELINE_EVENT, "event")
        addAsset("chosen")
        phone.writer.update(tables.children, "child") { it.copy(photoAssetId = "chosen") }
        assertEquals("chosen", picture())

        phone.writer.update(tables.children, "child") { it.copy(photoAssetId = null) }
        assertEquals("photo", picture())

        phone.writer.update(tables.children, "child") { it.copy(photoAssetId = "chosen") }
        phone.writer.remove(tables.mediaAssets, "chosen")
        assertEquals("photo", picture())
    }

    @Test
    fun reportsVideosAndRemovedRowsDoNotCount() = runTest {
        addChild()
        addEvent("event", birth)
        attach("photo", Tables.TIMELINE_EVENT, "event")
        addEvent("later", birth.plusDays(1))
        attach("report", Tables.TIMELINE_EVENT, "later", role = MediaRole.REPORT)
        attach("video", Tables.TIMELINE_EVENT, "later", mimeType = "video/mp4")
        val detached = attach("detached", Tables.TIMELINE_EVENT, "later")
        phone.writer.remove(tables.mediaLinks, detached.id)
        attach("deleted", Tables.TIMELINE_EVENT, "later")
        phone.writer.remove(tables.mediaAssets, "deleted")
        addEvent("removed", birth.plusDays(2))
        attach("of removed", Tables.TIMELINE_EVENT, "removed")
        phone.writer.remove(tables.timelineEvents, "removed")
        // The same ID in another table, and another child.
        attach("elsewhere", Tables.MEASUREMENT, "later")
        addChild("other")
        addEvent("theirs", birth.plusDays(3), childId = "other")
        attach("of other", Tables.TIMELINE_EVENT, "theirs")

        assertEquals("photo", picture())
    }

    @Test
    fun anExpectedBabyHasTheNewestUltrasound() = runTest {
        phone.writer.add(tables.pregnancies, PregnancyEntity("p", babyCount = 2))
        val twins = listOf(1, 2).map { index ->
            addChild(FixedIds.expectedBaby("p", index), pregnancyId = "p", birthDate = null).id
        }
        addUltrasound("second", "p", birth.minusDays(50))
        attach("scan 2", Tables.PREGNANCY_ENTRY, "second")
        addUltrasound("first", "p", birth.minusDays(100))
        attach("scan 1", Tables.PREGNANCY_ENTRY, "first")
        addUltrasound("third", "p", birth.minusDays(10))
        attach("paper", Tables.PREGNANCY_ENTRY, "third", role = MediaRole.REPORT)

        assertEquals(listOf("scan 2", "scan 2"), twins.map { picture(it) })
        assertEquals("scan 2", pictures.observeByPregnancy("p").first()?.id)

        // After the birth, the twin with a photo of its own has that one.
        addEvent("event", birth, childId = twins.first())
        attach("photo", Tables.TIMELINE_EVENT, "event")
        assertEquals(listOf("photo", "scan 2"), twins.map { picture(it) })
    }

    @Test
    fun theMediaOfARecordAreInOrder() = runTest {
        addUltrasound("later", "p", birth.minusDays(10))
        addUltrasound("earlier", "p", birth.minusDays(20))
        attach("c", Tables.PREGNANCY_ENTRY, "later", sortOrder = 2, role = MediaRole.REPORT)
        val link = attach("b", Tables.PREGNANCY_ENTRY, "later", sortOrder = 1)
        attach("a", Tables.PREGNANCY_ENTRY, "earlier", mimeType = "video/mp4")

        val media = phone.db.mediaLinkDao()
        val ofRecord = media.observeByOwner(Tables.PREGNANCY_ENTRY, "later").first()
        assertEquals(listOf("b", "c"), ofRecord.map { it.asset.id })
        assertEquals(
            LinkedMedia(
                asset = checkNotNull(phone.db.mediaAssetDao().findById("b")),
                linkId = link.id,
                ownerTable = Tables.PREGNANCY_ENTRY,
                ownerId = "later",
                role = MediaRole.PICTURE,
                caption = "caption b",
                sortOrder = 1,
            ),
            ofRecord.first(),
        )
        val ofPregnancy = media.observeByPregnancy("p").first()
        assertEquals(listOf("a", "b", "c"), ofPregnancy.map { it.media.asset.id })
        assertEquals(birth.minusDays(20), ofPregnancy.first().date)
    }

    @Test
    fun theMediaOfAllMeasurementsOfAChild() = runTest {
        listOf("first", "second", "removed", "theirs").forEach { id ->
            val childId = if (id == "theirs") "other" else "child"
            phone.writer.add(tables.measurements, MeasurementEntity(id, childId, birth))
            attach("later of $id", Tables.MEASUREMENT, id, sortOrder = 1)
        }
        attach("of first", Tables.MEASUREMENT, "first")
        val detached = attach("detached", Tables.MEASUREMENT, "first")
        phone.writer.remove(tables.mediaLinks, detached.id)
        attach("deleted", Tables.MEASUREMENT, "second")
        phone.writer.remove(tables.mediaAssets, "deleted")
        phone.writer.remove(tables.measurements, "removed")
        // The same ID in another table.
        attach("elsewhere", Tables.TIMELINE_EVENT, "first")

        val media = phone.db.mediaLinkDao()
        val all = media.observeByMeasurements("child").first()
        assertEquals(
            mapOf("first" to listOf("of first", "later of first"), "second" to listOf("later of second")),
            all.groupBy({ it.ownerId }, { it.asset.id }),
        )
        // The same as one by one.
        assertEquals(media.observeByOwner(Tables.MEASUREMENT, "first").first(), all.filter { it.ownerId == "first" })
    }

    @Test
    fun theChildPhotosAreASeries() = runTest {
        addEvent("second", birth.plusDays(30))
        addEvent("first", birth)
        phone.writer.add(
            tables.timelineEvents,
            TimelineEventEntity("party", "child", birth.plusDays(5), TimelineEventType.OTHER),
        )
        attach("2", Tables.TIMELINE_EVENT, "second")
        attach("1", Tables.TIMELINE_EVENT, "first")
        attach("cake", Tables.TIMELINE_EVENT, "party")

        assertEquals(
            listOf("1" to birth, "2" to birth.plusDays(30)),
            phone.db.mediaLinkDao().observeChildPhotos("child").first().map { it.media.asset.id to it.date },
        )
    }

    @Test
    fun onlyAssetsUnusedForLongAreCleanedUp() = runTest {
        addChild()
        addAsset("chosen")
        phone.writer.update(tables.children, "child") { it.copy(photoAssetId = "chosen") }
        addAsset("never linked")
        attach("linked", Tables.TIMELINE_EVENT, "event")
        val longAgo = attach("detached long ago", Tables.TIMELINE_EVENT, "event")
        phone.writer.remove(tables.mediaLinks, longAgo.id)
        val recently = attach("detached recently", Tables.TIMELINE_EVENT, "event")
        phone.wall.now = 9_000
        phone.writer.remove(tables.mediaLinks, recently.id)
        addAsset("new")

        assertEquals(
            setOf("never linked", "detached long ago"),
            phone.db.mediaAssetDao().findUnused(before = Hlc(5_000, 0, "cleanup")).map { it.id }.toSet(),
        )
    }
}
