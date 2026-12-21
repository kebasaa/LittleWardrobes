package io.github.kebasaa.littlewardrobes.data.repo

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MeasurementRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var measurements: MeasurementRepository

    private val day = LocalDate.of(2026, 11, 3)
    private val details = MeasurementDetails(day, heightCm = 68.5, weightKg = 7.9)

    @Before
    fun createRepository() {
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            MediaFiles(folder.root, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        measurements = MeasurementRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private suspend fun only(): MeasurementEntry = measurements.history("anna").first().single()

    private suspend fun addAsset(sha256: String): String = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = "image/jpeg", byteSize = 1),
    ).id

    @Test
    fun oneValueIsEnough() = runTest {
        listOf(
            MeasurementDetails(day, heightCm = 68.5),
            MeasurementDetails(day, weightKg = 7.9),
            MeasurementDetails(day, headCm = 43.0, note = "at the check-up"),
        ).forEach {
            assertEquals(it, measurements.create("anna", it).details)
        }
        assertEquals(3, measurements.measurements("anna").first().size)
        assertEquals(0, measurements.measurements("ben").first().size)
    }

    /** For the shoe size (INV-14). */
    @Test
    fun aFootLengthAloneIsEnough() = runTest {
        val foot = MeasurementDetails(day, footCm = 14.8)
        val created = measurements.create("anna", foot)
        assertEquals(foot, created.details)

        // A height added later keeps the foot length.
        measurements.update(created.id, foot, foot.copy(heightCm = 92.0))
        assertEquals(MeasurementDetails(day, heightCm = 92.0, footCm = 14.8), only().measurement.details)
        // Taking away everything but the foot length is fine; taking away the foot length too is not.
        measurements.update(created.id, foot.copy(heightCm = 92.0), foot)
        assertEquals(foot, only().measurement.details)
        try {
            measurements.update(created.id, foot, MeasurementDetails(day))
            fail("Accepted")
        } catch (_: IllegalArgumentException) {
            // As it should be.
        }
        assertEquals(foot, only().measurement.details)
    }

    @Test
    fun withoutAnyValueItIsRefused() = runTest {
        val created = measurements.create("anna", details)

        listOf<suspend () -> Unit>(
            { measurements.create("anna", MeasurementDetails(day, note = "nothing")) },
            { measurements.create("anna", MeasurementDetails(day, heightCm = 0.0)) },
            { measurements.update(created.id, details, MeasurementDetails(day)) },
        ).forEach { attempt ->
            try {
                attempt()
                fail("Accepted")
            } catch (_: IllegalArgumentException) {
                // As it should be.
            }
        }
        assertEquals(details, only().measurement.details)
    }

    @Test
    fun theHistoryIsNewestFirstWhateverTheOrderOfEntry() = runTest {
        measurements.create("anna", details)
        measurements.create("anna", details.copy(date = day.minusMonths(2)))
        measurements.create("anna", details.copy(date = day.plusMonths(1)))

        assertEquals(
            listOf(day.plusMonths(1), day, day.minusMonths(2)),
            measurements.history("anna").first().map { it.measurement.date },
        )
    }

    /** "Done when" of WP-3.2: a correction is dated, everything else keeps its time. */
    @Test
    fun aCorrectionChangesOnlyTheClockOfItsField() = runTest {
        val created = measurements.create("anna", details)
        val changed = measurements.update(created.id, details, details.copy(weightKg = 8.1))!!

        assertEquals(8.1, changed.weightKg!!, 0.0)
        assertEquals(created.sync.createdAt, changed.sync.createdAt)
        assertTrue(changed.sync.updatedAt > created.sync.updatedAt)
        val later = changed.sync.fieldClocks.filter { (field, clock) -> clock != created.sync.fieldClocks[field] }
        assertEquals(mapOf("weightKg" to changed.sync.updatedAt), later)
    }

    @Test
    fun savingWithoutAChangeWritesNothing() = runTest {
        val created = measurements.create("anna", details)
        assertEquals(created, measurements.update(created.id, details, details))
    }

    /** The other parent's change arrives while the form is open here. */
    @Test
    fun savingKeepsWhatAnotherPhoneChangedInTheMeantime() = runTest {
        val created = measurements.create("anna", details)
        phone.writer.update(phone.tables.measurements, created.id) { it.copy(heightCm = 69.0, note = "standing") }

        measurements.update(created.id, details, details.copy(weightKg = null))

        assertEquals(MeasurementDetails(day, heightCm = 69.0, note = "standing"), only().measurement.details)
    }

    @Test
    fun twoCorrectionsTogetherNeverLeaveItWithoutAValue() = runTest {
        val created = measurements.create("anna", details)
        phone.writer.update(phone.tables.measurements, created.id) { it.copy(heightCm = null) }

        measurements.update(created.id, details, details.copy(weightKg = null))

        assertEquals(MeasurementDetails(day, heightCm = 68.5), only().measurement.details)
    }

    @Test
    fun aRemovedOneIsKeptAndComesBackWithItsPhotos() = runTest {
        val created = measurements.create("anna", details, attach = listOf(addAsset("aa")))

        assertTrue(measurements.remove(created.id))
        assertEquals(emptyList<MeasurementEntry>(), measurements.history("anna").first())
        val row = phone.db.measurementDao().findById(created.id)!!
        assertEquals(details, row.details)
        assertEquals(row.sync.deletedAt, row.sync.fieldClocks[SyncMeta.DELETED_AT])

        // It is no longer there to be changed.
        assertNull(measurements.update(created.id, details, details.copy(heightCm = 70.0)))

        measurements.restore(created.id)
        assertEquals(details, only().measurement.details)
        assertEquals(listOf("aa"), only().media.map { it.asset.sha256 })
    }

    @Test
    fun photosAreAttachedAndDetachedWhenItIsSaved() = runTest {
        val created = measurements.create("anna", details, attach = listOf(addAsset("aa"), addAsset("bb")))
        val links = only().media
        assertEquals(listOf("aa", "bb"), links.map { it.asset.sha256 })
        assertEquals(setOf(MediaRole.PICTURE), links.map { it.role }.toSet())

        measurements.update(
            created.id,
            details,
            details,
            attach = listOf(addAsset("cc")),
            detach = listOf(links.first().linkId),
        )
        assertEquals(listOf("bb", "cc"), only().media.map { it.asset.sha256 })
        // CHD-08: none of them becomes the profile picture by itself.
        assertNull(phone.db.pictureDao().observeByChild("anna").first())
    }

    @Test
    fun eachMeasurementInTheHistoryHasItsOwnPhotos() = runTest {
        measurements.create("anna", details, attach = listOf(addAsset("aa"), addAsset("bb")))
        measurements.create("anna", details.copy(date = day.minusMonths(1)))
        measurements.create("anna", details.copy(date = day.minusMonths(2)), attach = listOf(addAsset("cc")))
        measurements.create("ben", details, attach = listOf(addAsset("dd")))

        assertEquals(
            listOf(listOf("aa", "bb"), emptyList(), listOf("cc")),
            measurements.history("anna").first().map { entry -> entry.media.map { it.asset.sha256 } },
        )
    }

    /** The history is read when its photos are: a change of a value alone has to arrive too. */
    @Test
    fun theHistoryFollowsChangesWithoutPhotos() = runTest {
        measurements.history("anna").test {
            assertEquals(emptyList<MeasurementEntry>(), awaitItem())
            val created = measurements.create("anna", details)
            assertEquals(details, awaitItem().single().measurement.details)
            measurements.update(created.id, details, details.copy(weightKg = 8.1))
            assertEquals(8.1, awaitItem().single().measurement.weightKg)
            measurements.remove(created.id)
            assertEquals(emptyList<MeasurementEntry>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun thePhotosOfAFormAreFoundInTheirOrder() = runTest {
        val b = addAsset("bb")
        val a = addAsset("aa")
        assertEquals(listOf("aa", "bb"), measurements.photos(listOf(a, "unknown", b)).first().map { it.sha256 })
        assertEquals(emptyList<MediaAssetEntity>(), measurements.photos(emptyList()).first())
    }
}
