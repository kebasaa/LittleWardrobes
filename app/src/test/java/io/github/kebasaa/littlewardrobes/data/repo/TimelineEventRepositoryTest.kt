package io.github.kebasaa.littlewardrobes.data.repo

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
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
class TimelineEventRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var events: TimelineEventRepository

    private val day = LocalDate.of(2026, 3, 10)
    private val nursery = TimelineEventDetails(day, title = "First day at nursery", description = "She waved.")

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
        events = TimelineEventRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private suspend fun addAsset(sha256: String, mimeType: String = "image/jpeg"): String = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = mimeType, byteSize = 1),
    ).id

    private suspend fun media(eventId: String): List<String> = events.media(eventId).first().map { it.asset.sha256 }

    private suspend fun series(childId: String = "anna"): List<SeriesPhoto> = events.photoSeries(childId).first()

    private suspend fun assertRefused(attempt: suspend () -> Unit) {
        try {
            attempt()
        } catch (_: IllegalArgumentException) {
            return
        }
        fail("Accepted")
    }

    /** "Done when" of WP-5.2: the series, whatever the order in which the photos were added. */
    @Test
    fun theSeriesIsInTheOrderOfTime() = runTest {
        events.addPhotos(
            "anna",
            listOf(
                TimelineEventDetails(day, description = "With a hat") to listOf(addAsset("c"), addAsset("d")),
                TimelineEventDetails(day.minusDays(30)) to listOf(addAsset("b")),
            ),
        )
        events.addPhotos("anna", listOf(TimelineEventDetails(day.minusDays(60)) to listOf(addAsset("a"))))
        events.addPhotos("ben", listOf(TimelineEventDetails(day) to listOf(addAsset("e"))))
        events.addEvent("anna", nursery, listOf(addAsset("f")))

        val photos = series()
        assertEquals(listOf("a", "b", "c", "d"), photos.map { it.asset.sha256 })
        assertEquals(listOf(day.minusDays(60), day.minusDays(30), day, day), photos.map { it.date })
        assertEquals(listOf(null, null, "With a hat", "With a hat"), photos.map { it.caption })
        assertEquals(1, photos.drop(2).map { it.eventId }.distinct().size)
        assertEquals(4, photos.map { it.linkId }.distinct().size)
    }

    @Test
    fun theSeriesHasNoVideos() = runTest {
        val video = addAsset("v", mimeType = "video/mp4")
        events.addPhotos("anna", listOf(TimelineEventDetails(day) to listOf(video, addAsset("a"))))
        assertEquals(listOf("a"), series().map { it.asset.sha256 })
    }

    @Test
    fun aChangedCaptionArrivesInTheSeries() = runTest {
        val added = events.addPhotos("anna", listOf(TimelineEventDetails(day) to listOf(addAsset("a")))).single()
        events.photoSeries("anna").test {
            assertNull(awaitItem().single().caption)
            events.update(added.id, added.details, added.details.copy(description = "Two teeth"))
            assertEquals("Two teeth", awaitItem().single().caption)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** TL-05: only a measurement of the same day, also if its date was changed later. */
    @Test
    fun theLinkedMeasurementIsShownOnItsDay() = runTest {
        val measurement =
            phone.writer.add(phone.tables.measurements, MeasurementEntity("m", "anna", day, heightCm = 80.0))
        events.addPhotos("anna", listOf(TimelineEventDetails(day, measurementId = "m") to listOf(addAsset("a"))))
        assertEquals(measurement, series().single().measurement)

        phone.writer.update(phone.tables.measurements, "m") { it.copy(date = day.plusDays(1)) }
        assertNull(series().single().measurement)
    }

    @Test
    fun anIncompleteEntryIsRefused() = runTest {
        assertRefused { events.addPhotos("anna", listOf(TimelineEventDetails(day) to emptyList())) }
        assertRefused { events.addPhotos("anna", emptyList()) }
        assertRefused { events.addEvent("anna", TimelineEventDetails(day, description = "No title")) }
    }

    @Test
    fun anEventIsStoredWithItsPhotosAndVideos() = runTest {
        val added = events.addEvent("anna", nursery, listOf(addAsset("a"), addAsset("v", "video/mp4")))
        assertEquals(nursery, events.event(added.id).first()?.details)
        assertEquals(TimelineEventType.OTHER, added.type)
        assertEquals(listOf("a", "v"), media(added.id))
    }

    /** What the other phone changed in the meantime stays. */
    @Test
    fun onlyWhatWasChangedInTheFormIsWritten() = runTest {
        val added = events.addEvent("anna", nursery, listOf(addAsset("a"), addAsset("b")))
        phone.writer.update(phone.tables.timelineEvents, added.id) { it.copy(description = "She sang.") }
        val first = events.media(added.id).first().first()

        val saved = events.update(
            added.id,
            before = nursery,
            after = nursery.copy(title = "Nursery"),
            attach = listOf(addAsset("c")),
            detach = listOf(first.linkId),
        )
        assertEquals(nursery.copy(title = "Nursery", description = "She sang."), saved?.details)
        assertEquals(listOf("b", "c"), media(added.id))
    }

    @Test
    fun aRemovedEntryComesBackWithItsPhotos() = runTest {
        val added = events.addPhotos("anna", listOf(TimelineEventDetails(day) to listOf(addAsset("a")))).single()
        assertTrue(events.remove(added.id))
        assertNull(events.event(added.id).first())
        assertEquals(emptyList<SeriesPhoto>(), series())
        assertNull(events.update(added.id, added.details, added.details.copy(description = "Too late")))

        assertEquals(added.details, events.restore(added.id)?.details)
        assertEquals(listOf("a"), series().map { it.asset.sha256 })
        assertNull(events.restore("unknown"))
    }

    @Test
    fun thePhotosOfAFormAreFoundInTheirOrder() = runTest {
        val ids = listOf(addAsset("b"), addAsset("a"))
        assertEquals(ids, events.addedMedia(ids).first().map { it.id })
        assertEquals(emptyList<MediaAssetEntity>(), events.addedMedia(emptyList()).first())
    }
}
