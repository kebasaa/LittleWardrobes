package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InventoryRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var inventory: InventoryRepository
    private lateinit var shirt: InventoryItemEntity
    private lateinit var vest: InventoryItemEntity
    private lateinit var towel: InventoryItemEntity

    @Before
    fun addItems() = runBlocking {
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        phone.writer.add(
            phone.tables.inventoryCategories,
            InventoryCategoryEntity("tops", "child", InventoryKind.CLOTHING, sortOrder = 1),
        )
        phone.writer.add(
            phone.tables.inventoryCategories,
            InventoryCategoryEntity("bath", "child", InventoryKind.ESSENTIAL, sortOrder = 2),
        )
        shirt = addItem("shirt", "tops", sortOrder = 1)
        vest = addItem("vest", "tops", sortOrder = 2)
        towel = addItem("towel", "bath", sortOrder = 1)
    }

    private suspend fun addItem(id: String, categoryId: String, sortOrder: Int): InventoryItemEntity =
        phone.writer.add(
            phone.tables.inventoryItems,
            InventoryItemEntity(id, "child", categoryId, illustrationKey = "ill_$id", sortOrder = sortOrder),
        )

    private suspend fun stored(id: String): InventoryLineEntity =
        requireNotNull(phone.db.inventoryLineDao().findById(id))

    @Test
    fun everyOneOfManyQuickTapsCounts() = runTest {
        // Ten, so that the ten taps on minus never reach zero, whatever the order.
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 10, want = 6)
        withContext(Dispatchers.Default) {
            List(40) { launch { inventory.changeHave(line.id, if (it % 4 == 0) -1 else 1) } }.joinAll()
        }
        assertEquals(30, stored(line.id).haveCount)
        assertEquals(6, stored(line.id).wantCount)
    }

    @Test
    fun countsNeverGoBelowZero() = runTest {
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 1, want = 1)
        repeat(3) {
            inventory.changeHave(line.id, -1)
            inventory.changeWant(line.id, -1)
        }
        assertEquals(0, stored(line.id).haveCount)
        assertEquals(0, stored(line.id).wantCount)

        inventory.changeHave(line.id, 1)
        inventory.changeWant(line.id, 2)
        assertEquals(1, stored(line.id).haveCount)
        assertEquals(2, stored(line.id).wantCount)
    }

    /** So that "have" from one phone and "want" from the other are both kept (B8). */
    @Test
    fun aChangedCountMovesOnlyItsOwnClock() = runTest {
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 4, want = 6)
        phone.wall.now += 1_000
        val changed = requireNotNull(inventory.changeHave(line.id, 1))

        assertEquals(5, changed.haveCount)
        assertEquals(changed.sync.updatedAt, changed.sync.fieldClocks["haveCount"])
        assertEquals(line.sync.fieldClocks["wantCount"], changed.sync.fieldClocks["wantCount"])
    }

    @Test
    fun aRemovedLineIsNotChanged() = runTest {
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 4)
        phone.writer.remove(phone.tables.inventoryLines, line.id)

        assertNull(inventory.changeHave(line.id, 1))
        assertEquals(4, stored(line.id).haveCount)
    }

    @Test
    fun thereIsOneLineForEachItemSizeAndSeason() = runTest {
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 4, want = 6)
        assertEquals(line, inventory.addLine(shirt, "eu68", Season.WINTER, have = 1, want = 1))

        inventory.addLine(shirt, "eu68", Season.SUMMER)
        inventory.addLine(shirt, "eu74", Season.WINTER)
        inventory.addLine(vest, "eu68", Season.WINTER)
        assertEquals(4, inventory.lines("child", InventoryKind.CLOTHING).first().size)
        assertEquals(
            listOf("shirt", "vest"),
            inventory.clothing("child", "eu68", Season.WINTER).first().map { it.line.itemId },
        )
    }

    @Test
    fun aRemovedLineComesBackWithTheNewCounts() = runTest {
        val line = inventory.addLine(shirt, "eu68", Season.WINTER, have = 4, want = 6, note = "old")
        phone.writer.remove(phone.tables.inventoryLines, line.id)

        val again = inventory.addLine(shirt, "eu68", Season.WINTER, want = 3)
        assertEquals(line.id, again.id)
        assertEquals(listOf(0, 3), listOf(again.haveCount, again.wantCount))
        assertNull(again.note)
        assertEquals(1, inventory.lines("child", InventoryKind.CLOTHING).first().size)
    }

    @Test
    fun aLineNeedsBothSizeAndSeasonOrNeither() = runTest {
        val essential = inventory.addLine(towel, sizeKey = null, season = null, want = 2)
        assertEquals(listOf(essential), inventory.lines("child", InventoryKind.ESSENTIAL).first().map { it.line })

        val halves = listOf("eu68" to null, null to Season.WINTER)
        halves.forEach { (sizeKey, season) ->
            val result = runCatching { inventory.addLine(shirt, sizeKey, season) }
            assertEquals(true, result.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(true, runCatching { inventory.addLine(shirt, "eu68", Season.WINTER, have = -1) }.isFailure)
    }

    @Test
    fun stillNeededListsWhatIsMissing() = runTest {
        val some = inventory.addLine(shirt, "eu68", Season.WINTER, have = 4, want = 6)
        val enough = inventory.addLine(vest, "eu68", Season.WINTER, have = 5, want = 2)
        val none = inventory.addLine(vest, "eu74", Season.SUMMER, want = 3)
        inventory.addLine(shirt, "eu74", Season.SUMMER)
        inventory.addLine(towel, sizeKey = null, season = null, want = 1)

        assertEquals(listOf(2, 0, 3), listOf(some, enough, none).map { it.missingCount })
        assertEquals(
            listOf(some, none),
            inventory.stillNeeded("child", InventoryKind.CLOTHING).first().map { it.line },
        )
        assertEquals(
            setOf(
                InventorySection("eu68", Season.WINTER, lineCount = 2, missingCount = 2),
                InventorySection("eu74", Season.SUMMER, lineCount = 2, missingCount = 3),
            ),
            inventory.sections("child").first().toSet(),
        )

        repeat(2) { inventory.changeHave(some.id, 1) }
        assertEquals(
            listOf(none.id),
            inventory.stillNeeded("child", InventoryKind.CLOTHING).first().map { it.line.id },
        )
    }

    @Test
    fun theLatestRecordedSizeCounts() = runTest {
        assertNull(inventory.recordedSize("child").first())
        suspend fun record(id: String, sizeKey: String, day: Int) = phone.writer.add(
            phone.tables.clothingSizeRecords,
            ClothingSizeRecordEntity(id, "child", LocalDate.of(2026, 5, day), sizeKey),
        )
        record("new", "eu74", day = 9)
        record("old", "eu68", day = 2)
        assertEquals("eu74", inventory.recordedSize("child").first())
    }
}
