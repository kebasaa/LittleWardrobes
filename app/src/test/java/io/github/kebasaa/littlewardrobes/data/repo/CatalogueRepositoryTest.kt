package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueItem
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANNA = "anna"
private const val BEN = "ben"

@RunWith(RobolectricTestRunner::class)
class CatalogueRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var repository: CatalogueRepository
    private lateinit var inventory: InventoryRepository

    private val builtIn = ApplicationProvider.getApplicationContext<Context>().assets.let {
        InventoryCatalogueLoader.load(it, SizeSlots.load(it))
    }
    private val tShirt: CatalogueItem = checkNotNull(builtIn.item("clothing.t_shirt"))
    private val blouse: CatalogueItem = checkNotNull(builtIn.item("clothing.blouse"))
    private val towel: CatalogueItem = checkNotNull(builtIn.item("essential.towel"))

    private val summer68 = InventoryPlace("eu68", Season.SUMMER)
    private val winter74 = InventoryPlace("eu74", Season.WINTER)
    private val essentials = InventoryPlace()

    @Before
    fun createRepository() {
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        repository = CatalogueRepository(phone.db, phone.tables, phone.writer, inventory)
    }

    private suspend fun clothing(childId: String = ANNA): List<InventoryLineDetails> =
        inventory.lines(childId, InventoryKind.CLOTHING).first()

    private suspend fun lineIds(childId: String = ANNA): Set<String> = clothing(childId).map { it.line.id }.toSet()

    private suspend fun categories(childId: String = ANNA): List<InventoryCategoryEntity> =
        repository.categories(childId, InventoryKind.CLOTHING).first()

    private suspend fun items(childId: String = ANNA): List<InventoryItemEntity> = repository.items(childId).first()

    private suspend fun assertRefused(change: suspend () -> Unit) {
        val error = try {
            change()
            null
        } catch (e: IllegalArgumentException) {
            e
        }
        assertNotNull("Not refused", error)
    }

    @Test
    fun theFirstSelectionCreatesTheRowsOfTheCatalogue() = runTest {
        assertEquals(emptyList<InventoryCategoryEntity>(), categories())
        val line = repository.addBuiltIn(ANNA, tShirt, summer68, want = 5)

        val category = categories().single()
        assertEquals(FixedIds.inventoryCategory(ANNA, "clothing.tops"), category.id)
        assertEquals("clothing.tops", category.builtInKey)
        assertEquals(tShirt.category.sortOrder, category.sortOrder)
        assertNull(category.customName)

        val item = items().single()
        assertEquals(FixedIds.inventoryItem(ANNA, "clothing.t_shirt"), item.id)
        assertEquals(category.id, item.categoryId)
        assertEquals("ill_t_shirt", item.illustrationKey)

        assertEquals(FixedIds.inventoryLine(item.id, "eu68", "SUMMER"), line.id)
        assertEquals(0 to 5, line.haveCount to line.wantCount)
        assertEquals(setOf(item.id), repository.selectedItems(ANNA, summer68).first())
        assertEquals(emptySet<String>(), repository.selectedItems(ANNA, winter74).first())
        assertEquals(emptyList<InventoryItemEntity>(), items(BEN))
    }

    @Test
    fun addingWhatIsThereChangesNothing() = runTest {
        val line = repository.addBuiltIn(ANNA, tShirt, summer68, want = 5)
        inventory.changeHave(line.id, 3)
        repository.renameItem(line.itemId, "Band shirt")
        val before = clothing()

        repository.addBuiltIn(ANNA, tShirt, summer68, want = 1)
        assertEquals(before, clothing())

        // In another size it is the same item, with the name the parents gave it.
        repository.addBuiltIn(ANNA, tShirt, winter74)
        assertEquals(listOf("Band shirt", "Band shirt"), clothing().map { it.itemCustomName })
        assertEquals(1, items().size)
    }

    @Test
    fun essentialsHaveNeitherSizeNorSeason() = runTest {
        val line = repository.addBuiltIn(ANNA, towel, essentials, want = 2)
        assertEquals(FixedIds.inventoryLine(line.itemId, null, null), line.id)
        assertEquals(setOf(line.itemId), repository.selectedItems(ANNA, essentials).first())
        assertEquals(
            listOf(InventoryKind.ESSENTIAL),
            repository.categories(ANNA, InventoryKind.ESSENTIAL).first().map { it.kind },
        )
        assertEquals(emptyList<InventoryLineDetails>(), clothing())

        assertRefused { repository.addBuiltIn(ANNA, towel, summer68) }
        assertRefused { repository.addBuiltIn(ANNA, tShirt, essentials) }
    }

    @Test
    fun anOwnItemGoesIntoABuiltInAnOwnOrANewCategory() = runTest {
        repository.createItem(ANNA, " Costume ", ItemCategory.New("Dressing up"), "ill_blouse", summer68)
        val dressingUp = categories().single()
        assertEquals("Dressing up", dressingUp.customName)
        assertNull(dressingUp.builtInKey)
        assertEquals(InventoryKind.CLOTHING, dressingUp.kind)

        repository.createItem(ANNA, "Cape", ItemCategory.Own(dressingUp.id), "ill_custom", summer68)
        repository.createItem(ANNA, "Grandma's top", ItemCategory.BuiltIn(tShirt.category), "ill_custom", summer68)
        repository.addBuiltIn(ANNA, blouse, summer68)

        // Built-in ones first, own ones after them in the order they were added.
        assertEquals(
            listOf(null to "clothing.blouse", "Grandma's top" to null, "Costume" to null, "Cape" to null),
            clothing().map { it.itemCustomName to it.itemBuiltInKey },
        )
        assertEquals(listOf("clothing.tops", null), categories().map { it.builtInKey })
        val costume = items().first { it.customName == "Costume" }
        assertEquals("ill_blouse", costume.illustrationKey)
        assertNotEquals(FixedIds.inventoryItem(ANNA, "Costume"), costume.id)

        // It can be added to other sizes like any other item.
        assertNotNull(repository.addOwn(costume.id, winter74))
        assertEquals(setOf(costume.id), repository.selectedItems(ANNA, winter74).first())
    }

    @Test
    fun anOwnItemChangesInAllSizesAndKeepsItsCounts() = runTest {
        val line = repository.createItem(ANNA, "Cape", ItemCategory.New("Dressing up"), "ill_custom", summer68)
        repository.addOwn(line.itemId, winter74)
        inventory.changeHave(line.id, 2)

        repository.changeOwnItem(
            line.itemId,
            " Cloak ",
            ItemCategory.BuiltIn(tShirt.category),
            "ill_blouse",
            InventoryKind.CLOTHING,
        )
        val item = items().single()
        assertEquals(listOf(line.itemId, "Cloak", "ill_blouse"), listOf(item.id, item.customName, item.illustrationKey))
        assertEquals(listOf("clothing.tops", "clothing.tops"), clothing().map { it.categoryBuiltInKey })
        assertEquals(2, clothing().first { it.line.id == line.id }.line.haveCount)
        // The category is still there for other items.
        assertEquals(setOf(null, "Dressing up"), categories().map { it.customName }.toSet())

        repository.changeOwnItem(
            line.itemId,
            "Cloak",
            ItemCategory.New("Carnival"),
            "ill_blouse",
            InventoryKind.CLOTHING,
        )
        assertEquals(listOf("Carnival", "Carnival"), clothing().map { it.categoryCustomName })
    }

    @Test
    fun onlyAnOwnItemThatIsThereCanBeChangedAndNeedsAName() = runTest {
        suspend fun change(itemId: String, name: String) = repository.changeOwnItem(
            itemId,
            name,
            ItemCategory.New("Carnival"),
            "ill_blouse",
            InventoryKind.CLOTHING,
        )

        val shirt = repository.addBuiltIn(ANNA, tShirt, summer68)
        assertRefused { change(shirt.itemId, "Tee") }
        val own = repository.createItem(ANNA, "Cape", ItemCategory.BuiltIn(tShirt.category), "ill_custom", summer68)
        assertRefused { change(own.itemId, " ") }
        assertEquals("Cape", items().first { it.id == own.itemId }.customName)

        repository.removeItem(own.itemId)
        assertNull(change(own.itemId, "Cloak"))
        // None of them left its new category behind.
        assertEquals(listOf("clothing.tops"), categories().map { it.builtInKey })
    }

    @Test
    fun nothingIsLeftOfAnOwnItemWithoutAName() = runTest {
        assertRefused { repository.createItem(ANNA, "  ", ItemCategory.New("Dressing up"), "ill_custom", summer68) }
        assertRefused { repository.createItem(ANNA, "Cape", ItemCategory.New(""), "ill_custom", summer68) }
        assertEquals(emptyList<InventoryCategoryEntity>(), categories())
        assertEquals(emptyList<InventoryItemEntity>(), items())
    }

    @Test
    fun aRenameIsOnlyForThisChild() = runTest {
        val anna = repository.addBuiltIn(ANNA, tShirt, summer68)
        repository.addBuiltIn(BEN, tShirt, summer68)

        repository.renameItem(anna.itemId, " Tee ")
        repository.renameCategory(FixedIds.inventoryCategory(ANNA, "clothing.tops"), "Shirts")
        assertEquals("Tee" to "Shirts", clothing().single().let { it.itemCustomName to it.categoryCustomName })
        assertEquals(null to null, clothing(BEN).single().let { it.itemCustomName to it.categoryCustomName })

        repository.renameItem(anna.itemId, null)
        repository.renameCategory(FixedIds.inventoryCategory(ANNA, "clothing.tops"), "")
        assertEquals(null to null, clothing().single().let { it.itemCustomName to it.categoryCustomName })
    }

    @Test
    fun anOwnItemAndAnOwnCategoryKeepAName() = runTest {
        val line = repository.createItem(ANNA, "Cape", ItemCategory.New("Dressing up"), "ill_custom", summer68)
        val category = categories().single().id

        assertRefused { repository.renameItem(line.itemId, " ") }
        assertRefused { repository.renameCategory(category, null) }
        assertEquals("Cape" to "Dressing up", clothing().single().let { it.itemCustomName to it.categoryCustomName })

        repository.renameItem(line.itemId, "Cloak")
        repository.renameCategory(category, "Costumes")
        assertEquals("Cloak" to "Costumes", clothing().single().let { it.itemCustomName to it.categoryCustomName })
    }

    @Test
    fun notesAreForOneLineOrOneCategory() = runTest {
        val summer = repository.addBuiltIn(ANNA, tShirt, summer68)
        val winter = repository.addBuiltIn(ANNA, tShirt, winter74)
        repository.setLineNote(summer.id, " from grandma ")
        repository.setCategoryNote(clothing().first().categoryId, "cotton")

        val notes = clothing().associate { it.line.id to (it.line.note to it.categoryNote) }
        assertEquals(mapOf(summer.id to ("from grandma" to "cotton"), winter.id to (null to "cotton")), notes)

        repository.setLineNote(summer.id, " ")
        assertNull(clothing().first { it.line.id == summer.id }.line.note)
    }

    @Test
    fun linesOfClothingAreMarkedAsNeutral() = runTest {
        val summer = repository.addBuiltIn(ANNA, tShirt, summer68).id
        val winter = repository.addBuiltIn(ANNA, tShirt, winter74).id
        val towels = repository.addBuiltIn(ANNA, towel, essentials).id
        suspend fun neutral() = clothing().filter { it.line.isNeutral }.map { it.line.id }.toSet()

        assertEquals(emptySet<String>(), neutral())
        assertEquals(mapOf(summer to NeutralMark.None), repository.setNeutral(listOf(summer), true))
        assertEquals(setOf(summer), neutral())
        // Only what has changed, for undoing it. Essentials have no mark.
        assertEquals(
            mapOf(winter to NeutralMark.None),
            repository.setNeutral(listOf(summer, winter, towels, "unknown"), true),
        )
        assertEquals(setOf(summer, winter), neutral())
        repository.setNeutral(listOf(winter), false)
        assertEquals(setOf(summer), neutral())
    }

    @Test
    fun onlySomePiecesCanBeNeutral() = runTest {
        val line = repository.addBuiltIn(ANNA, tShirt, summer68).id
        inventory.changeHave(line, 5)
        suspend fun mark() = clothing().single().line.neutralMark

        val before = repository.setNeutralPieces(line, 2)
        assertEquals(NeutralMark(isMarked = true, count = 2), mark())
        // Marking the whole category keeps the number.
        assertEquals(emptyMap<String, NeutralMark>(), repository.setNeutral(listOf(line), true))

        val some = repository.setNeutralPieces(line, 5)
        assertEquals(NeutralMark.All, mark())
        repository.restoreMarks(some)
        assertEquals(NeutralMark(isMarked = true, count = 2), mark())
        repository.restoreMarks(before)
        assertEquals(NeutralMark.None, mark())

        repository.setNeutralPieces(line, 2)
        repository.setNeutralPieces(line, 0)
        assertEquals(NeutralMark.None, mark())
    }

    @Test
    fun aRemovedLineThatIsChosenAgainHasNoNeutralMark() = runTest {
        val line = repository.addBuiltIn(ANNA, tShirt, summer68)
        repository.setNeutral(listOf(line.id), true)
        val removal = repository.removeItem(line.itemId, summer68)
        repository.undo(removal)
        assertTrue(clothing().single().line.isNeutral)

        repository.removeItem(line.itemId, summer68)
        repository.addBuiltIn(ANNA, tShirt, summer68)
        assertFalse(clothing().single().line.isNeutral)
    }

    @Test
    fun aRemovedLineLeavesTheItemAndItsName() = runTest {
        val line = repository.addBuiltIn(ANNA, tShirt, summer68, want = 5)
        val other = repository.addBuiltIn(ANNA, tShirt, winter74)
        inventory.changeHave(line.id, 2)
        repository.renameItem(line.itemId, "Tee")
        assertTrue(repository.isItemElsewhere(line.itemId, summer68))

        val removal = repository.removeItem(line.itemId, summer68)
        assertEquals(InventoryRemoval(lineIds = listOf(line.id)), removal)
        assertEquals(setOf(other.id), lineIds())
        assertEquals("Tee", items().single().customName)
        assertFalse(repository.isItemElsewhere(line.itemId, winter74))
        assertTrue(repository.removeItem(line.itemId, summer68).isEmpty)

        repository.undo(removal)
        val restored = clothing().first { it.line.id == line.id }
        assertEquals(2 to 5, restored.line.haveCount to restored.line.wantCount)
    }

    @Test
    fun undoBringsBackOnlyWhatThisRemovalRemoved() = runTest {
        val long = repository.addBuiltIn(ANNA, tShirt, InventoryPlace("eu62", Season.SUMMER))
        val summer = repository.addBuiltIn(ANNA, tShirt, summer68)
        val winter = repository.addBuiltIn(ANNA, tShirt, winter74)
        repository.removeItem(tShirtId(), InventoryPlace("eu62", Season.SUMMER))

        val removal = repository.removeItem(tShirtId())
        assertEquals(emptySet<String>(), lineIds())
        assertEquals(emptyList<InventoryItemEntity>(), items())

        repository.undo(removal)
        assertEquals(setOf(summer.id, winter.id), lineIds())
        assertFalse(long.id in lineIds())
    }

    private fun tShirtId(): String = FixedIds.inventoryItem(ANNA, "clothing.t_shirt")

    @Test
    fun choosingARemovedItemAgainDoesNotBringBackItsOldLines() = runTest {
        val summer = repository.addBuiltIn(ANNA, tShirt, summer68, want = 5)
        inventory.changeHave(summer.id, 4)
        repository.setLineNote(summer.id, "old")
        repository.addBuiltIn(ANNA, tShirt, winter74)
        repository.renameItem(tShirtId(), "Tee")
        repository.removeItem(tShirtId())

        repository.addBuiltIn(ANNA, tShirt, summer68, want = 3)
        val line = clothing().single()
        assertEquals(summer.id, line.line.id)
        assertEquals(0 to 3, line.line.haveCount to line.line.wantCount)
        assertNull(line.line.note)
        assertNull(line.itemCustomName)
    }

    @Test
    fun aCategoryGoesWithAllThatIsInIt() = runTest {
        val shirt = repository.addBuiltIn(ANNA, tShirt, summer68)
        val cape = repository.createItem(ANNA, "Cape", ItemCategory.BuiltIn(tShirt.category), "ill_custom", winter74)
        val gone = repository.addBuiltIn(ANNA, blouse, summer68)
        repository.removeItem(gone.itemId)
        val trousers = repository.addBuiltIn(ANNA, checkNotNull(builtIn.item("clothing.trousers")), summer68)
        val ben = repository.addBuiltIn(BEN, tShirt, summer68)
        val tops = FixedIds.inventoryCategory(ANNA, "clothing.tops")
        assertTrue(repository.isCategoryElsewhere(tops, summer68))

        val removal = repository.removeCategory(tops)
        assertEquals(listOf(tops), removal.categoryIds)
        assertEquals(setOf(shirt.itemId, cape.itemId), removal.itemIds.toSet())
        assertEquals(setOf(shirt.id, cape.id), removal.lineIds.toSet())
        assertEquals(setOf(trousers.id), lineIds())
        assertEquals(setOf(ben.id), lineIds(BEN))

        repository.undo(removal)
        assertEquals(setOf(shirt.id, cape.id, trousers.id), lineIds())

        // Without the undo, choosing one item again brings back only that one.
        repository.removeCategory(tops)
        repository.addBuiltIn(ANNA, tShirt, summer68)
        assertEquals(setOf(shirt.id, trousers.id), lineIds())
        assertFalse(cape.itemId in items().map { it.id })
    }

    @Test
    fun aCategoryCanBeRemovedFromOneSizeOnly() = runTest {
        val shirt = repository.addBuiltIn(ANNA, tShirt, summer68)
        val top = repository.addBuiltIn(ANNA, blouse, summer68)
        val winter = repository.addBuiltIn(ANNA, tShirt, winter74)

        val removal = repository.removeCategory(categories().single().id, summer68)
        assertEquals(InventoryRemoval(lineIds = removal.lineIds), removal)
        assertEquals(setOf(shirt.id, top.id), removal.lineIds.toSet())
        assertEquals(setOf(winter.id), lineIds())

        repository.undo(removal)
        assertEquals(setOf(shirt.id, top.id, winter.id), lineIds())
    }

    @Test
    fun aRemovedOwnItemCannotBeAdded() = runTest {
        val line = repository.createItem(ANNA, "Cape", ItemCategory.New("Dressing up"), "ill_custom", summer68)
        repository.removeItem(line.itemId)
        assertNull(repository.addOwn(line.itemId, winter74))
        assertEquals(emptySet<String>(), lineIds())
    }
}
