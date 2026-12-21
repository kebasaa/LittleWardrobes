package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The shoe size worn now (INV-14): from the foot length, or as the parents set it, whichever is newer. */
@RunWith(RobolectricTestRunner::class)
class ShoeSizeRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val sizes = ShoeSizes.load(assets)

    private lateinit var shoeSizes: ShoeSizeRepository

    private val day = LocalDate.of(2026, 11, 3)

    @Before
    fun createRepository() {
        shoeSizes = ShoeSizeRepository(phone.db, phone.tables, phone.writer, CompletableDeferred(sizes))
    }

    private suspend fun measureFoot(date: LocalDate, footCm: Double) {
        phone.writer.add(phone.tables.measurements, MeasurementEntity(uuidV7(), "anna", date, footCm = footCm))
    }

    private suspend fun status(): ShoeSizeStatus? = shoeSizes.status("anna").first()

    @Test
    fun withNeitherTheSizeIsNotKnown() = runTest {
        // A measurement without a foot length says nothing about shoes.
        phone.writer.add(phone.tables.measurements, MeasurementEntity(uuidV7(), "anna", day, heightCm = 90.0))
        assertNull(status())
        assertEquals("shoe_eu16", shoeSizes.startingSize("anna").key)
    }

    @Test
    fun aFootLengthAloneGivesAnEstimate() = runTest {
        measureFoot(day.minusMonths(3), 13.0)
        measureFoot(day, 14.8)

        val status = status()
        // 148 mm and 12 mm to grow: 160 mm, EU 24.
        assertEquals("shoe_eu24", status?.size?.key)
        assertEquals(ShoeSizeBasis.FootLength(day, 14.8), status?.basis)
        assertTrue(status?.isEstimate == true)
        assertEquals("shoe_eu24", shoeSizes.startingSize("anna").key)
    }

    @Test
    fun aSizeSetAloneCounts() = runTest {
        shoeSizes.create("anna", ShoeSizeDetails(day, "shoe_eu25"))

        val status = status()
        assertEquals("shoe_eu25", status?.size?.key)
        assertEquals(ShoeSizeBasis.SetByParents(day), status?.basis)
        assertFalse(status?.isEstimate == true)
    }

    @Test
    fun aSizeSetLaterThanTheFootLengthCounts() = runTest {
        measureFoot(day, 14.8)
        shoeSizes.create("anna", ShoeSizeDetails(day.plusDays(10), "shoe_eu26"))

        val expected = ShoeSizeStatus(checkNotNull(sizes["shoe_eu26"]), ShoeSizeBasis.SetByParents(day.plusDays(10)))
        assertEquals(expected, status())
    }

    /** The parents tried shoes on, which tells more than the measured foot. */
    @Test
    fun aSizeSetOnTheDayOfTheFootLengthCounts() = runTest {
        shoeSizes.create("anna", ShoeSizeDetails(day, "shoe_eu23"))
        measureFoot(day, 14.8)

        assertEquals("shoe_eu23", status()?.size?.key)
        assertEquals(ShoeSizeBasis.SetByParents(day), status()?.basis)
    }

    @Test
    fun aLaterFootLengthCountsOverAnEarlierSize() = runTest {
        shoeSizes.create("anna", ShoeSizeDetails(day.minusMonths(2), "shoe_eu22"))
        measureFoot(day, 14.8)

        assertEquals("shoe_eu24", status()?.size?.key)
        assertTrue(status()?.isEstimate == true)
    }

    @Test
    fun aFootTooLongForEverySizeLeavesTheSizeSet() = runTest {
        shoeSizes.create("anna", ShoeSizeDetails(day.minusMonths(2), "shoe_eu40"))
        measureFoot(day, 26.0)

        assertEquals(ShoeSizeBasis.SetByParents(day.minusMonths(2)), status()?.basis)
    }

    @Test
    fun aSizeFromANewerVersionIsLeftOut() = runTest {
        shoeSizes.create("anna", ShoeSizeDetails(day.minusMonths(2), "shoe_eu25"))
        shoeSizes.create("anna", ShoeSizeDetails(day, "shoe_eu99"))

        assertEquals("shoe_eu25", status()?.size?.key)
    }

    @Test
    fun theHistoryIsKeptAndCanBeCorrected() = runTest {
        val first = shoeSizes.create("anna", ShoeSizeDetails(day.minusMonths(2), "shoe_eu22"))
        val second = shoeSizes.create("anna", ShoeSizeDetails(day, "shoe_eu23"))
        assertEquals(listOf("shoe_eu23", "shoe_eu22"), shoeSizes.history("anna").first().map { it.sizeKey })

        shoeSizes.update(second.id, second.details, ShoeSizeDetails(day, "shoe_eu24"))
        assertEquals("shoe_eu24", status()?.size?.key)

        assertTrue(shoeSizes.remove(second.id))
        assertEquals(listOf(first.id), shoeSizes.history("anna").first().map { it.id })
        assertEquals("shoe_eu22", status()?.size?.key)

        shoeSizes.restore(second.id)
        assertEquals("shoe_eu24", status()?.size?.key)
    }

    /** Without a size worn now, the shoes view opens on the largest size that has shoes. */
    @Test
    fun opensOnTheLargestSizeWithShoes() = runTest {
        val inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        val catalogue = CatalogueRepository(phone.db, phone.tables, phone.writer, inventory)
        val builtIn = InventoryCatalogueLoader.load(assets, SizeSlots.load(assets), sizes)
        val trainers = checkNotNull(builtIn.item("shoes.trainers"))
        catalogue.addBuiltIn("anna", trainers, InventoryPlace("shoe_eu22", Season.YEAR_ROUND), want = 1)
        catalogue.addBuiltIn("anna", trainers, InventoryPlace("shoe_eu27", Season.YEAR_ROUND), want = 1)

        assertEquals("shoe_eu27", shoeSizes.startingSize("anna").key)
    }

    /** The rule itself, without the database. */
    @Test
    fun theNewerOfTheTwoCounts() {
        fun foot(date: LocalDate, cm: Double) = MeasurementEntity(uuidV7(), "anna", date, footCm = cm)
        fun set(date: LocalDate, key: String) = ShoeSizeRecordEntity(uuidV7(), "anna", date, key)

        assertNull(currentShoeSize(sizes, emptyList(), emptyList()))
        assertEquals("shoe_eu24", currentShoeSize(sizes, listOf(foot(day, 14.8)), emptyList())?.size?.key)
        assertEquals("shoe_eu20", currentShoeSize(sizes, emptyList(), listOf(set(day, "shoe_eu20")))?.size?.key)
        assertEquals(
            "shoe_eu20",
            currentShoeSize(sizes, listOf(foot(day, 14.8)), listOf(set(day, "shoe_eu20")))?.size?.key,
        )
        assertEquals(
            "shoe_eu24",
            currentShoeSize(sizes, listOf(foot(day, 14.8)), listOf(set(day.minusDays(1), "shoe_eu20")))?.size?.key,
        )
    }
}
