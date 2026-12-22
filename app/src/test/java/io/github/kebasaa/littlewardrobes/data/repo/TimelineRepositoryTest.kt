package io.github.kebasaa.littlewardrobes.data.repo

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The rows themselves are tested in TimelineDaoTest. */
@RunWith(RobolectricTestRunner::class)
class TimelineRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var measurements: MeasurementRepository
    private lateinit var sizes: ClothingSizeRepository
    private lateinit var shoeSizes: ShoeSizeRepository
    private lateinit var milestones: MilestoneRepository
    private lateinit var events: TimelineEventRepository
    private lateinit var pregnancies: PregnancyRepository
    private lateinit var timeline: TimelineRepository

    private val birth = LocalDate.of(2025, 1, 10)
    private val measured = MeasurementDetails(birth.plusMonths(6), heightCm = 68.5, weightKg = 7.9)
    private val smile = MilestoneRecordEntity.builtInKey("social.first_smile")

    @Before
    fun createRepositories() {
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            MediaFiles(folder.root, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        measurements = MeasurementRepository(phone.db, phone.tables, phone.writer, mediaStore)
        sizes = ClothingSizeRepository(phone.db, phone.tables, phone.writer)
        // Only for the size worn now, which the timeline does not show.
        val allShoeSizes = CompletableDeferred<ShoeSizes>()
        shoeSizes = ShoeSizeRepository(phone.db, phone.tables, phone.writer, allShoeSizes)
        milestones = MilestoneRepository(phone.db, phone.tables, phone.writer, mediaStore)
        events = TimelineEventRepository(phone.db, phone.tables, phone.writer, mediaStore)
        pregnancies = PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
        timeline = TimelineRepository(phone.db, measurements, sizes, shoeSizes, milestones, events, pregnancies)
    }

    private suspend fun addChild(id: String = "anna") =
        phone.writer.add(phone.tables.children, ChildEntity(id, birthDate = birth))

    private suspend fun entries(childId: String = "anna"): List<TimelineEntry> = timeline.entries(childId).first()

    private suspend fun recordSmile(): MilestoneRecordEntity =
        checkNotNull(milestones.record("anna", smile, MilestoneDetails(Achieved.AtAge(1, 2))))

    /** "Done when" of WP-5.1: all kinds in one list, each with its own record. */
    @Test
    fun mixedEntriesComeWithTheirRecords() = runTest {
        addChild()
        addChild("ben")
        val measurement = measurements.create("anna", measured)
        val milestone = recordSmile()
        val size = sizes.create("anna", ClothingSizeDetails(birth.plusMonths(3), "eu62"))
        val event = phone.writer.add(
            phone.tables.timelineEvents,
            TimelineEventEntity("event", "anna", birth.plusMonths(8), TimelineEventType.OTHER, title = "Nursery"),
        )
        measurements.create("ben", measured)

        val entries = entries()
        assertEquals(listOf(event.id, measurement.id, size.id, milestone.id), entries.map { it.row.id })
        assertEquals(
            listOf(
                TimelineKind.OTHER_EVENT,
                TimelineKind.MEASUREMENT,
                TimelineKind.CLOTHING_SIZE,
                TimelineKind.MILESTONE,
            ),
            entries.map { it.row.kind },
        )
        assertEquals(listOf(null, measurement, null, null), entries.map { it.measurement })
        assertEquals(listOf(null, null, size, null), entries.map { it.size })
        assertEquals(listOf(null, null, null, milestone), entries.map { it.milestone })
        // The row has only the first day; the record still knows the range.
        assertTrue(entries.last().row.isDateApproximate)
        assertEquals(Achieved.AtAge(1, 2), entries.last().milestone?.achieved)
    }

    /** Shoe sizes are entries like the clothing sizes (INV-14). */
    @Test
    fun aShoeSizeIsThereAndComesBack() = runTest {
        addChild()
        val shoes = shoeSizes.create("anna", ShoeSizeDetails(birth.plusMonths(12), "shoe_eu20"))
        val row = entries().single().row
        assertEquals(listOf(TimelineKind.SHOE_SIZE, shoes.id, "shoe_eu20"), listOf(row.kind, row.id, row.subject))

        shoeSizes.remove(shoes.id)
        assertEquals(emptyList<TimelineEntry>(), entries())
        assertTrue(timeline.restore(shoes.id))
        assertEquals(shoes.id, entries().single().row.id)
    }

    /** The row of the timeline does not have the value, so it stays the same. */
    @Test
    fun aCorrectedValueArrives() = runTest {
        addChild()
        val created = measurements.create("anna", measured)
        timeline.entries("anna").test {
            assertEquals(68.5, awaitItem().single().measurement?.heightCm)
            measurements.update(created.id, measured, measured.copy(heightCm = 69.0))
            assertEquals(69.0, awaitItem().single().measurement?.heightCm)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** PREG-09, "Done when" of WP-5.4: twins share the entries, and each sees only its own values. */
    @Test
    fun thePregnancyIsThereWithTheValuesOfThisBaby() = runTest {
        val dueDate = birth.plusDays(9)
        val id = pregnancies.create(PregnancyDetails(dueDate, babyCount = 2)).id
        val scan = PregnancyEntryDetails(
            date = birth.minusDays(100),
            kind = PregnancyEntryKind.ULTRASOUND,
            motherWeightKg = 64.2,
            babies = mapOf(1 to BabyValues(heartRateBpm = 148), 2 to BabyValues(heartRateBpm = 152)),
        )
        val entry = pregnancies.addEntry(id, scan)
        val (first, second) =
            pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth), 2 to BabyBirth(birth))).map { it.id }
        val measurement = measurements.create(first, measured)

        assertEquals(listOf(measurement.id, entry.id), entries(first).map { it.row.id })
        val ofFirst = checkNotNull(entries(first).last().pregnancy)
        assertEquals(dueDate, ofFirst.profile.pregnancy.dueDate)
        assertEquals(scan.copy(babies = mapOf(1 to BabyValues(heartRateBpm = 148))), ofFirst.details)
        val ofSecond = checkNotNull(entries(second).single().pregnancy)
        assertEquals(scan.copy(babies = mapOf(2 to BabyValues(heartRateBpm = 152))), ofSecond.details)

        pregnancies.removeEntry(entry.id)
        assertEquals(listOf(measurement.id), entries(first).map { it.row.id })
        assertTrue(timeline.restore(entry.id))
        assertEquals(listOf(entry.id), entries(second).map { it.row.id })
    }

    /** They are in another table than the entry, and the due date is in a third one. */
    @Test
    fun aCorrectedValueOfThePregnancyArrives() = runTest {
        val details = PregnancyDetails(birth)
        val id = pregnancies.create(details).id
        val checkup = PregnancyEntryDetails(birth.minusDays(30), PregnancyEntryKind.CHECKUP)
        val entry = pregnancies.addEntry(id, checkup)
        val child = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth))).single().id
        timeline.entries(child).test {
            assertEquals(checkup, awaitItem().single().pregnancy?.details)

            val corrected = checkup.copy(babies = mapOf(1 to BabyValues(estimatedWeightG = 2400)))
            pregnancies.updateEntry(entry.id, checkup, corrected)
            var latest = awaitItem().single().pregnancy
            while (latest?.details != corrected) latest = awaitItem().single().pregnancy

            pregnancies.update(id, details, details.copy(dueDate = birth.plusDays(3)))
            while (latest?.profile?.pregnancy?.dueDate != birth.plusDays(3)) latest = awaitItem().single().pregnancy
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aRemovalIsUndoneWhateverItWas() = runTest {
        addChild()
        val measurement = measurements.create("anna", measured)
        val size = sizes.create("anna", ClothingSizeDetails(birth, "eu56"))
        val milestone = recordSmile()
        val event = events.addEvent("anna", TimelineEventDetails(birth.plusMonths(8), title = "Nursery"))
        val all = entries().map { it.row.id }
        assertEquals(setOf(measurement.id, size.id, milestone.id, event.id), all.toSet())

        measurements.remove(measurement.id)
        sizes.remove(size.id)
        milestones.remove(milestone.id)
        events.remove(event.id)
        assertEquals(emptyList<TimelineEntry>(), entries())

        all.forEach { assertTrue(timeline.restore(it)) }
        assertEquals(all, entries().map { it.row.id })
        assertFalse(timeline.restore("unknown"))
    }

    @Test
    fun theThumbnailIsFoundByItsId() = runTest {
        addChild()
        val asset = phone.writer.add(
            phone.tables.mediaAssets,
            MediaAssetEntity(FixedIds.mediaAsset("aa"), sha256 = "aa", mimeType = "image/jpeg", byteSize = 1),
        )
        measurements.create("anna", measured, attach = listOf(asset.id))

        assertEquals(asset.id, entries().single().row.thumbnailAssetId)
        assertEquals("aa", timeline.picture(asset.id).first()?.sha256)
        assertNull(timeline.picture("unknown").first())
    }
}
