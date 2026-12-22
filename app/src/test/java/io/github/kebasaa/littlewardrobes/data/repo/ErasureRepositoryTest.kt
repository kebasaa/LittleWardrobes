package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SizeOverrideEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.io.ByteArrayInputStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Deleting for good (CHD-10): nothing of the child is left, and nothing of the others is missing. */
@RunWith(RobolectricTestRunner::class)
class ErasureRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var mediaStore: MediaStore
    private lateinit var pregnancies: PregnancyRepository
    private lateinit var erasure: ErasureRepository

    private val day = LocalDate.of(2026, 9, 25)

    @Before
    fun createRepositories() {
        mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            MediaFiles(folder.root, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        pregnancies = PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
        erasure = ErasureRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    /** A photo with its file. */
    private suspend fun addPhoto(content: String): MediaAssetEntity =
        mediaStore.importFrom("image/jpeg", "photo.jpg") { ByteArrayInputStream(content.toByteArray()) }

    private suspend fun addChild(id: String, photoAssetId: String? = null) {
        phone.writer.add(phone.tables.children, ChildEntity(id, birthDate = day, photoAssetId = photoAssetId))
    }

    /** A row of [childId] in every table that has any, and [photo] in an event. Returns table and ID of each. */
    private suspend fun fill(childId: String, photo: MediaAssetEntity): List<Pair<String, String>> =
        with(phone.tables) {
            val id = { name: String -> "$name-$childId" }
            val writer = phone.writer
            writer.add(
                inventoryCategories,
                InventoryCategoryEntity(id("category"), childId, InventoryKind.CLOTHING, customName = "Hats"),
            )
            writer.add(
                inventoryItems,
                InventoryItemEntity(id("item"), childId, id("category"), customName = "Hat", illustrationKey = "hat"),
            )
            writer.add(
                inventoryLines,
                InventoryLineEntity(id("line"), childId, id("item"), sizeKey = "eu68", season = Season.SUMMER),
            )
            writer.add(measurements, MeasurementEntity(id("measurement"), childId, day, heightCm = 60.0))
            writer.add(clothingSizeRecords, ClothingSizeRecordEntity(id("size"), childId, day, "eu68"))
            writer.add(sizeOverrides, SizeOverrideEntity(id("override"), childId, "eu68", day))
            writer.add(shoeSizeRecords, ShoeSizeRecordEntity(id("shoes"), childId, day, "shoe_eu20"))
            writer.add(
                milestoneRecords,
                MilestoneRecordEntity(id("milestone"), childId, MilestoneRecordEntity.builtInKey("gross.walk_alone")),
            )
            writer.add(
                timelineEvents,
                TimelineEventEntity(id("event"), childId, day, TimelineEventType.CHILD_PHOTO),
            )
            writer.add(mediaLinks, MediaLinkEntity(id("link"), photo.id, Tables.TIMELINE_EVENT, id("event")))
            phone.db.photoReminderDao().save(PhotoReminderEntity(childId, intervalDays = 30, nextDue = day))
            listOf(
                Tables.INVENTORY_CATEGORY to id("category"),
                Tables.INVENTORY_ITEM to id("item"),
                Tables.INVENTORY_LINE to id("line"),
                Tables.MEASUREMENT to id("measurement"),
                Tables.CLOTHING_SIZE_RECORD to id("size"),
                Tables.SIZE_OVERRIDE to id("override"),
                Tables.SHOE_SIZE_RECORD to id("shoes"),
                Tables.MILESTONE_RECORD to id("milestone"),
                Tables.TIMELINE_EVENT to id("event"),
                Tables.MEDIA_LINK to id("link"),
                Tables.CHILD to childId,
            )
        }

    /** Whether the row is in the database at all, also as a removed one. */
    private suspend fun isStored(row: Pair<String, String>): Boolean =
        phone.tables.all.single { it.name == row.first }.dao.findById(row.second) != null

    private suspend fun stored(rows: List<Pair<String, String>>): List<Pair<String, String>> =
        rows.filter { isStored(it) }

    private suspend fun babies(pregnancyId: String): List<String> =
        phone.db.erasureDao().childrenOf(pregnancyId).map { it.id }

    // A child

    @Test
    fun nothingOfTheChildIsLeftAndTheOtherOneIsUntouched() = runTest {
        val photo = addPhoto("of Anna")
        val other = addPhoto("of Ben")
        addChild("anna")
        addChild("ben")
        val anna = fill("anna", photo)
        val ben = fill("ben", other)
        phone.writer.add(
            phone.tables.inventoryTransfers,
            InventoryTransferEntity("transfer", "anna", "ben", TransferMode.COPY, day, scope = "{}", lineCount = 1),
        )
        assertEquals(anna + ben, stored(anna + ben))

        erasure.eraseChild("anna")

        assertEquals(ben, stored(anna + ben))
        assertEquals(false, isStored(Tables.INVENTORY_TRANSFER to "transfer"))
        assertNull(phone.db.photoReminderDao().findByChild("anna"))
        assertNotNull(phone.db.photoReminderDao().findByChild("ben"))
        assertNull(phone.db.mediaAssetDao().findById(photo.id))
        assertNull(mediaStore.fileOf(photo))
        assertNotNull(mediaStore.fileOf(other))
        assertEquals(1, folder.root.walk().count { it.isFile })
    }

    /** Removed rows are kept for an undo, but not after this. */
    @Test
    fun whatWasRemovedBeforeGoesTooAndSoDoesAnArchivedChild() = runTest {
        val photo = addPhoto("of Anna")
        addChild("anna")
        val rows = fill("anna", photo)
        phone.writer.remove(phone.tables.measurements, "measurement-anna")
        phone.writer.remove(phone.tables.timelineEvents, "event-anna")
        phone.writer.remove(phone.tables.mediaLinks, "link-anna")
        ChildRepository(phone.db, phone.tables, phone.writer).archive("anna")
        assertEquals(rows, stored(rows))

        erasure.eraseChild("anna")

        assertEquals(emptyList<Pair<String, String>>(), stored(rows))
        assertNull(mediaStore.fileOf(photo))
    }

    @Test
    fun aPhotoThatAnotherChildHasTooIsKept() = runTest {
        val both = addPhoto("of both")
        val profile = addPhoto("profile")
        addChild("anna", photoAssetId = profile.id)
        addChild("ben", photoAssetId = both.id)
        fill("anna", both)

        erasure.eraseChild("anna")

        assertNotNull(phone.db.mediaAssetDao().findById(both.id))
        assertNotNull(mediaStore.fileOf(both))
        assertNull(mediaStore.fileOf(profile))
    }

    @Test
    fun theChangeLogSaysSoAndTheOpenConflictsAreGone() = runTest {
        addChild("anna")
        addChild("ben")
        listOf("anna", "ben").forEach {
            phone.db.syncConflictDao().insert(
                SyncConflictEntity(
                    tableName = Tables.CHILD,
                    rowId = it,
                    field = "name",
                    keptValue = "\"Anna\"",
                    otherValue = "\"Anne\"",
                    otherDevice = "other",
                    otherHlc = Hlc(1_000, 0, "other"),
                ),
            )
        }

        erasure.eraseChild("anna")

        val last = phone.db.changeLogDao().findAfter("phone", after = null, limit = 100).last()
        assertEquals(Tables.CHILD to "anna", last.tableName to last.rowId)
        assertEquals(listOf("ben"), phone.db.syncConflictDao().observeOpen().first().map { it.rowId })
    }

    @Test
    fun anUnknownChildChangesNothing() = runTest {
        addChild("anna")
        erasure.eraseChild("unknown")
        assertEquals(true, isStored(Tables.CHILD to "anna"))
    }

    // A pregnancy

    private suspend fun addCheckup(pregnancyId: String, photo: MediaAssetEntity, vararg babies: Int): String =
        pregnancies.addEntry(
            pregnancyId,
            PregnancyEntryDetails(
                day,
                PregnancyEntryKind.ULTRASOUND,
                babies = babies.associateWith { BabyValues(heartRateBpm = 150) },
            ),
            listOf(NewMedia(photo.id, MediaRole.PICTURE)),
        ).id

    private suspend fun valuesOf(pregnancyId: String): Set<Int> =
        pregnancies.entries(pregnancyId).first().flatMap { it.details.babies.keys }.toSet()

    @Test
    fun aPregnancyGoesWithItsBabiesEntriesAndPictures() = runTest {
        val photo = addPhoto("scan")
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, null))).id
        val entry = addCheckup(id, photo, 1, 2)
        val rows = fill(FixedIds.expectedBaby(id, 2), addPhoto("photo"))

        erasure.erasePregnancy(id)

        assertEquals(emptyList<Pair<String, String>>(), stored(rows))
        assertEquals(emptyList<String>(), babies(id))
        assertEquals(false, isStored(Tables.PREGNANCY to id))
        assertEquals(false, isStored(Tables.PREGNANCY_ENTRY to entry))
        assertEquals(emptyList<String>(), phone.db.erasureDao().babyValues(entry))
        assertEquals(0, folder.root.walk().count { it.isFile })
    }

    /** Also the baby that was set aside before: it is in no list, so nobody could delete it later. */
    @Test
    fun thePregnancyGoesWithItsOnlyChild() = runTest {
        val photo = addPhoto("scan")
        val both = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        val id = pregnancies.create(both).id
        pregnancies.update(id, both, PregnancyDetails(babyCount = 1, names = listOf(null), setAside = setOf(2)))
        addCheckup(id, photo, 1)
        val child = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(day))).single()

        erasure.eraseChild(child.id)

        assertEquals(emptyList<String>(), babies(id))
        assertEquals(false, isStored(Tables.PREGNANCY to id))
        assertNull(mediaStore.fileOf(photo))
    }

    /** The other twin is a child of its own, also if its birth has not been entered yet. */
    @Test
    fun aTwinWhoseBirthIsNotEnteredYetStays() = runTest {
        val photo = addPhoto("scan")
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia"))).id
        addCheckup(id, photo, 1, 2)
        val second = FixedIds.expectedBaby(id, 2)
        val rows = fill(second, addPhoto("photo"))
        val first = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(day))).single()

        erasure.eraseChild(first.id)

        assertEquals(rows.toSet(), stored(rows).toSet())
        assertEquals(listOf(second), babies(id))
        assertEquals(setOf(2), valuesOf(id))
        assertNotNull(mediaStore.fileOf(photo))
        // Not among the profiles by itself, but it can be reopened.
        assertEquals(PregnancyStatus.CLOSED, checkNotNull(pregnancies.pregnancy(id).first()).pregnancy.status)
        pregnancies.reopen(id)
        val profile = checkNotNull(pregnancies.pregnancy(id).first())
        assertEquals(listOf(2), profile.babyNumbers)
        assertEquals(listOf("Mia"), profile.names)
    }

    /** The app said that nothing is deleted when the parents counted one baby fewer. */
    @Test
    fun aBabySetAsideBeforeTheBirthStaysWithWhatWasRecorded() = runTest {
        val twins = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        val one = PregnancyDetails(names = listOf(null), setAside = setOf(2))
        val id = pregnancies.create(twins).id
        val second = FixedIds.expectedBaby(id, 2)
        val rows = fill(second, addPhoto("photo"))
        pregnancies.update(id, twins, one)
        val first = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(day))).single()

        erasure.eraseChild(first.id)

        assertEquals(rows.toSet(), stored(rows).toSet())
        assertEquals(listOf(second), babies(id))
        assertEquals(PregnancyStatus.CLOSED, checkNotNull(pregnancies.pregnancy(id).first()).pregnancy.status)

        // Without anything recorded, there is nothing to keep the pregnancy for.
        val other = pregnancies.create(twins).id
        pregnancies.update(other, twins, one)
        erasure.eraseChild(pregnancies.recordBirth(other, mapOf(1 to BabyBirth(day))).single().id)
        assertEquals(false, isStored(Tables.PREGNANCY to other))
        assertEquals(emptyList<String>(), babies(other))
    }

    @Test
    fun aTwinLeavesThePregnancyToTheOtherOne() = runTest {
        val photo = addPhoto("scan")
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, null))).id
        addCheckup(id, photo, 1, 2)
        val (first, second) = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(day), 2 to BabyBirth(day)))

        erasure.eraseChild(first.id)

        assertEquals(listOf(second.id), babies(id))
        assertEquals(setOf(2), valuesOf(id))
        assertNotNull(mediaStore.fileOf(photo))
        val profile = checkNotNull(pregnancies.pregnancy(id).first())
        assertEquals(PregnancyStatus.BORN, profile.pregnancy.status)
        assertEquals(listOf(2), profile.babyNumbers)

        // And with the other one it goes too.
        erasure.eraseChild(second.id)
        assertEquals(false, isStored(Tables.PREGNANCY to id))
        assertNull(mediaStore.fileOf(photo))
    }
}
