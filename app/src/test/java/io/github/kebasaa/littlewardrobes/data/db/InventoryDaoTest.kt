package io.github.kebasaa.littlewardrobes.data.db

import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InventoryDaoTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val lines get() = phone.db.inventoryLineDao()

    private suspend fun addCategory(
        id: String,
        sortOrder: Int,
        kind: InventoryKind = InventoryKind.CLOTHING,
        childId: String = "child",
    ) = phone.writer.add(
        phone.tables.inventoryCategories,
        InventoryCategoryEntity(id, childId, kind, builtInKey = "key.$id", note = "note $id", sortOrder = sortOrder),
    )

    private suspend fun addItem(id: String, categoryId: String, sortOrder: Int = 0, childId: String = "child") =
        phone.writer.add(
            phone.tables.inventoryItems,
            InventoryItemEntity(
                id = id,
                childId = childId,
                categoryId = categoryId,
                customName = "my $id",
                illustrationKey = "ill_$id",
                sortOrder = sortOrder,
            ),
        )

    private suspend fun addLine(
        itemId: String,
        sizeKey: String? = "eu68",
        season: Season? = Season.WINTER,
        have: Int = 0,
        want: Int = 0,
        childId: String = "child",
    ) = phone.writer.add(
        phone.tables.inventoryLines,
        InventoryLineEntity(
            id = FixedIds.inventoryLine(itemId, sizeKey, season?.name),
            childId = childId,
            itemId = itemId,
            sizeKey = sizeKey,
            season = season,
            haveCount = have,
            wantCount = want,
        ),
    )

    @Test
    fun oneLineForEachItemSizeAndSeason() = runTest {
        val line = addLine("item", have = 4, want = 6)
        assertEquals(line, addLine("item", have = 1, want = 1))
        val summer = addLine("item", season = Season.SUMMER)
        val larger = addLine("item", sizeKey = "eu74")
        val essential = addLine("towel", sizeKey = null, season = null)

        assertEquals(line, lines.findLive("item", "eu68", Season.WINTER))
        assertEquals(summer, lines.findLive("item", "eu68", Season.SUMMER))
        assertEquals(larger, lines.findLive("item", "eu74", Season.WINTER))
        assertEquals(essential, lines.findLive("towel", null, null))
        assertNull(lines.findLive("item", null, null))
        assertNull(lines.findLive("towel", "eu68", Season.WINTER))
        assertEquals(listOf(line, summer, larger), lines.findByItem("item"))
    }

    @Test
    fun aRemovedLineIsRevived() = runTest {
        val line = addLine("item", have = 4, want = 6)
        phone.writer.remove(phone.tables.inventoryLines, line.id)
        assertNull(lines.findLive("item", "eu68", Season.WINTER))
        assertNull(lines.observeById(line.id).first())
        assertEquals(4, lines.findById(line.id)?.haveCount)

        val revived = addLine("item", have = 1, want = 5)
        assertEquals(line.id, revived.id)
        assertEquals(revived, lines.findLive("item", "eu68", Season.WINTER))
        assertEquals(1, revived.haveCount)
    }

    @Test
    fun linesComeWithTheirItemAndCategory() = runTest {
        addCategory("tops", sortOrder = 2)
        addCategory("bodysuits", sortOrder = 1)
        addItem("shirt", "tops")
        addItem("long", "bodysuits", sortOrder = 2)
        addItem("short", "bodysuits", sortOrder = 1)
        val shirt = addLine("shirt")
        addLine("long")
        addLine("short")
        addLine("short", season = Season.SUMMER)
        addLine("short", sizeKey = "eu74")
        addCategory("tops2", sortOrder = 1, childId = "other")
        addItem("shirt2", "tops2", childId = "other")
        addLine("shirt2", childId = "other")

        val rows = lines.observeBySizeAndSeason("child", "eu68", Season.WINTER).first()
        assertEquals(listOf("short", "long", "shirt"), rows.map { it.line.itemId })
        assertEquals(
            InventoryLineDetails(
                line = shirt,
                itemBuiltInKey = null,
                itemCustomName = "my shirt",
                illustrationKey = "ill_shirt",
                itemSortOrder = 0,
                categoryId = "tops",
                categoryKind = InventoryKind.CLOTHING,
                categoryBuiltInKey = "key.tops",
                categoryCustomName = null,
                categoryNote = "note tops",
                categorySortOrder = 2,
            ),
            rows.last(),
        )
        assertEquals(5, lines.observeByKind("child", InventoryKind.CLOTHING).first().size)
        assertEquals(4, lines.observeByCategory("bodysuits").first().size)
    }

    @Test
    fun essentialsHaveNoSizeAndSeason() = runTest {
        addCategory("bath", sortOrder = 1, kind = InventoryKind.ESSENTIAL)
        addCategory("tops", sortOrder = 2)
        addItem("towel", "bath")
        addItem("shirt", "tops")
        val towel = addLine("towel", sizeKey = null, season = null, want = 2)
        addLine("shirt")

        assertEquals(listOf(towel), lines.observeByKind("child", InventoryKind.ESSENTIAL).first().map { it.line })
        assertEquals(listOf(towel), lines.observeByCategory("bath").first().map { it.line })
        assertEquals(listOf(towel), lines.observeStillNeeded("child", InventoryKind.ESSENTIAL).first().map { it.line })
        assertEquals(
            emptyList<InventoryLineDetails>(),
            lines.observeStillNeeded("child", InventoryKind.CLOTHING).first(),
        )
    }

    @Test
    fun stillNeededAndTheSumsOfEachSection() = runTest {
        addCategory("tops", sortOrder = 1)
        addItem("shirt", "tops", sortOrder = 1)
        addItem("vest", "tops", sortOrder = 2)
        val some = addLine("shirt", have = 4, want = 6)
        addLine("vest", have = 5, want = 2)
        val none = addLine("vest", season = Season.SUMMER, have = 0, want = 3)
        addLine("shirt", season = Season.SUMMER, have = 2, want = 2)
        addLine("shirt", sizeKey = "eu74", have = 0, want = 0)
        phone.writer.remove(phone.tables.inventoryLines, addLine("vest", sizeKey = "eu74", want = 9).id)

        assertEquals(
            listOf(some, none),
            lines.observeStillNeeded("child", InventoryKind.CLOTHING).first().map { it.line },
        )
        // What one line has too many of does not make up for another one.
        assertEquals(
            setOf(
                InventorySection("eu68", Season.WINTER, lineCount = 2, missingCount = 2),
                InventorySection("eu68", Season.SUMMER, lineCount = 2, missingCount = 3),
                InventorySection("eu74", Season.WINTER, lineCount = 1, missingCount = 0),
            ),
            lines.observeSections("child").first().toSet(),
        )
    }

    @Test
    fun linesOfARemovedOrArchivedItemOrCategoryAreHidden() = runTest {
        listOf("a", "b", "c", "d").forEach { id ->
            addCategory("category-$id", sortOrder = 0)
            addItem("item-$id", "category-$id")
            addLine("item-$id", want = 1)
        }
        val archived = Instant.ofEpochMilli(5)
        phone.writer.remove(phone.tables.inventoryItems, "item-a")
        phone.writer.remove(phone.tables.inventoryCategories, "category-b")
        phone.writer.update(phone.tables.inventoryItems, "item-c") { it.copy(archivedAt = archived) }
        phone.writer.update(phone.tables.inventoryCategories, "category-d") { it.copy(archivedAt = archived) }

        assertEquals(emptyList<InventoryLineDetails>(), lines.observeByKind("child", InventoryKind.CLOTHING).first())
        assertEquals(emptyList<InventorySection>(), lines.observeSections("child").first())

        phone.writer.restore(phone.tables.inventoryItems, "item-a")
        assertEquals(
            listOf("item-a"),
            lines.observeStillNeeded("child", InventoryKind.CLOTHING).first().map { it.line.itemId },
        )
        assertEquals(
            listOf("category-a", "category-c", "category-d"),
            phone.db.inventoryCategoryDao().observeByChild("child", InventoryKind.CLOTHING).first().map { it.id },
        )
        assertEquals(4, phone.db.inventoryItemDao().observeByChild("child").first().size)
        assertEquals(
            listOf("item-b"),
            phone.db.inventoryItemDao().observeByCategory("category-b").first().map { it.id },
        )
    }

    @Test
    fun transfersAreListedForBothChildren() = runTest {
        suspend fun addTransfer(id: String, from: String, to: String, day: Int) = phone.writer.add(
            phone.tables.inventoryTransfers,
            InventoryTransferEntity(id, from, to, TransferMode.COPY, LocalDate.of(2026, 1, day), "{}", lineCount = 1),
        )
        addTransfer("old", "anna", "ben", day = 1)
        addTransfer("new", "ben", "cleo", day = 2)

        val transfers = phone.db.inventoryTransferDao()
        assertEquals(listOf("new", "old"), transfers.observeByChild("ben").first().map { it.id })
        assertEquals(listOf("old"), transfers.observeByChild("anna").first().map { it.id })
    }
}
