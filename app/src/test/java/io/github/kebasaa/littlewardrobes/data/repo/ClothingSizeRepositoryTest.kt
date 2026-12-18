package io.github.kebasaa.littlewardrobes.data.repo

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeSource
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClothingSizeRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var sizes: ClothingSizeRepository
    private lateinit var inventory: InventoryRepository

    private val day = LocalDate.of(2026, 11, 3)

    @Before
    fun createRepositories() {
        sizes = ClothingSizeRepository(phone.db, phone.tables, phone.writer)
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
    }

    private suspend fun keys(): List<String> = sizes.history("anna").first().map { it.sizeKey }

    @Test
    fun aNewSizeKeepsTheEarlierOnes() = runTest {
        sizes.create("anna", ClothingSizeDetails(day, "eu62"))
        val newer = sizes.create("anna", ClothingSizeDetails(day.plusMonths(2), "eu68"))

        assertEquals(listOf("eu68", "eu62"), keys())
        assertEquals(ClothingSizeSource.MANUAL, newer.source)
        assertTrue(sizes.history("ben").first().isEmpty())
    }

    /** The wardrobe opens on the size this gives. */
    @Test
    fun theWardrobeLearnsOfTheLatestSize() = runTest {
        inventory.recordedSize("anna").test {
            assertNull(awaitItem())
            sizes.create("anna", ClothingSizeDetails(day, "eu68"))
            assertEquals("eu68", awaitItem())

            // Added later for an earlier date: nothing changes.
            sizes.create("anna", ClothingSizeDetails(day.minusMonths(3), "eu62"))
            // Two on the same day: the one recorded last counts.
            val last = sizes.create("anna", ClothingSizeDetails(day, "eu74"))
            assertEquals("eu74", awaitItem())

            sizes.remove(last.id)
            assertEquals("eu68", awaitItem())
            sizes.restore(last.id)
            assertEquals("eu74", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aCorrectionWritesOnlyWhatChanged() = runTest {
        val before = ClothingSizeDetails(day, "eu68")
        val record = sizes.create("anna", before)
        phone.writer.update(phone.tables.clothingSizeRecords, record.id) { it.copy(date = day.minusDays(2)) }

        val changed = sizes.update(record.id, before, before.copy(sizeKey = "eu74"))!!

        assertEquals(ClothingSizeDetails(day.minusDays(2), "eu74"), changed.details)
        assertEquals(record.sync.createdAt, changed.sync.createdAt)
    }

    @Test
    fun anAcceptedSuggestionStaysOneUntilTheSizeIsChanged() = runTest {
        val before = ClothingSizeDetails(day, "eu68")
        val record = sizes.create("anna", before, ClothingSizeSource.ACCEPTED_PREDICTION)

        val moved = before.copy(date = day.minusDays(1))
        assertEquals(ClothingSizeSource.ACCEPTED_PREDICTION, sizes.update(record.id, before, moved)?.source)
        assertEquals(
            ClothingSizeSource.MANUAL,
            sizes.update(record.id, moved, moved.copy(sizeKey = "eu74"))?.source,
        )
    }

    @Test
    fun aRemovedRecordIsKept() = runTest {
        val record = sizes.create("anna", ClothingSizeDetails(day, "eu68"))
        assertTrue(sizes.remove(record.id))

        assertEquals(emptyList<String>(), keys())
        assertNotNull(phone.db.clothingSizeRecordDao().findById(record.id)?.sync?.deletedAt)
        assertNull(sizes.update(record.id, record.details, record.details.copy(sizeKey = "eu74")))
    }
}
