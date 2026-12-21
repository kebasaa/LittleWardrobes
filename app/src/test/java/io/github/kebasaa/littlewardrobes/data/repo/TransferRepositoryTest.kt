package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.domain.transfer.Wardrobe
import io.github.kebasaa.littlewardrobes.reference.inventory.CatalogueItem
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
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

private const val ANNA = "anna"
private const val BEN = "ben"

@RunWith(RobolectricTestRunner::class)
class TransferRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var transfers: TransferRepository
    private lateinit var children: ChildRepository
    private lateinit var catalogue: CatalogueRepository
    private lateinit var inventory: InventoryRepository

    private val builtIn = ApplicationProvider.getApplicationContext<Context>().assets.let {
        InventoryCatalogueLoader.load(it, SizeSlots.load(it))
    }
    private val tShirt: CatalogueItem = checkNotNull(builtIn.item("clothing.t_shirt"))
    private val cardigan: CatalogueItem = checkNotNull(builtIn.item("clothing.cardigan"))
    private val towel: CatalogueItem = checkNotNull(builtIn.item("essential.hooded_towel"))

    private val summer68 = InventoryPlace("eu68", Season.SUMMER)
    private val date = LocalDate.of(2026, 3, 1)

    @Before
    fun createRepositories() {
        children = ChildRepository(phone.db, phone.tables, phone.writer)
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        catalogue = CatalogueRepository(phone.db, phone.tables, phone.writer, inventory)
        transfers = TransferRepository(
            phone.db,
            phone.tables,
            phone.writer,
            children,
            bornChildren = children.children.map { list -> list.map { ChildProfile(it, picture = null) } },
            today = { date },
        )
        runBlocking {
            addChild(ANNA)
            addChild(BEN)
        }
    }

    private suspend fun addChild(id: String, birthDate: LocalDate? = LocalDate.of(2025, 1, 10)) =
        phone.writer.add(phone.tables.children, ChildEntity(id, name = id, birthDate = birthDate))

    /** Returns the ID of the line. */
    private suspend fun add(
        childId: String,
        item: CatalogueItem,
        have: Int,
        want: Int,
        place: InventoryPlace = if (item.kind == InventoryKind.CLOTHING) summer68 else InventoryPlace(),
        note: String? = null,
    ): String {
        val line = catalogue.addBuiltIn(childId, item, place, want)
        inventory.changeHave(line.id, have)
        catalogue.setLineNote(line.id, note)
        return line.id
    }

    /** "Cape" in the category "Dressing up". Returns the ID of the line. */
    private suspend fun addCape(childId: String): String = catalogue.createItem(
        childId = childId,
        name = "Cape",
        category = ItemCategory.New("Dressing up"),
        illustration = "ill_custom",
        place = summer68,
    ).id

    private suspend fun wardrobe(childId: String): Wardrobe = transfers.wardrobe(childId).first()

    private suspend fun clothing(childId: String): List<InventoryLineDetails> =
        inventory.lines(childId, InventoryKind.CLOTHING).first()

    /** Have, want and note. */
    private suspend fun counts(childId: String): List<Triple<Int, Int, String?>> =
        wardrobe(childId).lines.map { Triple(it.have, it.want, it.note) }

    private suspend fun history(): List<InventoryTransferEntity> =
        phone.db.inventoryTransferDao().observeByChild(ANNA).first()

    private suspend fun copy(vararg lineIds: String): CompletedTransfer =
        checkNotNull(transfers.transfer(ANNA, BEN, lineIds.toSet(), TransferMode.COPY))

    private suspend fun move(vararg lineIds: String): CompletedTransfer =
        checkNotNull(transfers.transfer(ANNA, BEN, lineIds.toSet(), TransferMode.MOVE))

    @Test
    fun copyingLeavesTheOriginalUnchanged() = runTest {
        val shirt = add(ANNA, tShirt, 3, 5, note = "Small print")
        val towels = add(ANNA, towel, 2, 4)
        add(ANNA, cardigan, 1, 1)
        val before = wardrobe(ANNA)

        assertEquals(2, copy(shirt, towels).plan.lines.size)

        assertEquals(before, wardrobe(ANNA))
        assertEquals(listOf(Triple(3, 5, "Small print"), Triple(2, 4, null)), counts(BEN))
    }

    @Test
    fun movingEmptiesTheOriginal() = runTest {
        val shirt = add(ANNA, tShirt, 3, 5, note = "Small print")
        add(ANNA, cardigan, 1, 1)

        move(shirt)

        assertEquals(listOf(Triple(1, 1, null)), counts(ANNA))
        assertEquals(listOf(Triple(3, 5, "Small print")), counts(BEN))
        // Removed as everything is in this app: the row is still there.
        assertNotNull(checkNotNull(phone.db.inventoryLineDao().findById(shirt)).sync.deletedAt)
    }

    @Test
    fun oneEntryIsAddedToTheHistory() = runTest {
        val shirt = add(ANNA, tShirt, 3, 5)
        val towels = add(ANNA, towel, 2, 4)
        move(shirt, towels)

        val entry = history().single()
        assertEquals(ANNA to BEN, entry.fromChildId to entry.toChildId)
        assertEquals(TransferMode.MOVE, entry.mode)
        assertEquals(date, entry.date)
        assertEquals(2, entry.lineCount)
        assertTrue(entry.scope, "eu68" in entry.scope && "essential.hooded_towel" in entry.scope)
    }

    @Test
    fun namesPicturesAndOwnCategoriesGoAlong() = runTest {
        val cape = addCape(ANNA)
        val shirt = add(ANNA, tShirt, 1, 1)
        catalogue.renameItem(FixedIds.inventoryItem(ANNA, tShirt.key), "Band shirt")
        catalogue.setCategoryNote(FixedIds.inventoryCategory(ANNA, tShirt.category.key), "Cotton only")
        copy(cape, shirt)

        val lines = clothing(BEN)
        val bensCape = lines.single { it.itemCustomName == "Cape" }
        assertEquals("Dressing up", bensCape.categoryCustomName)
        assertEquals("ill_custom", bensCape.illustrationKey)
        assertEquals(BEN, bensCape.line.childId)
        val bensShirt = lines.single { it.itemCustomName == "Band shirt" }
        assertEquals("Cotton only", bensShirt.categoryNote)
        assertEquals(tShirt.illustration, bensShirt.illustrationKey)
    }

    @Test
    fun afterwardsTheTwoInventoriesAreIndependent() = runTest {
        val cape = addCape(ANNA)
        copy(cape)
        val bens = clothing(BEN).single()

        catalogue.renameItem(bens.line.itemId, "Red cape")
        catalogue.renameCategory(bens.categoryId, "Costumes")
        catalogue.setLineNote(bens.line.id, "Torn")
        inventory.changeHave(bens.line.id, 4)

        val annas = clothing(ANNA).single()
        assertEquals("Cape" to "Dressing up", annas.itemCustomName to annas.categoryCustomName)
        assertEquals(0 to null, annas.line.haveCount to annas.line.note)

        inventory.changeHave(cape, 1)
        assertEquals(4, clothing(BEN).single().line.haveCount)
    }

    @Test
    fun aLineThatIsThereAlreadyIsMerged() = runTest {
        val shirt = add(ANNA, tShirt, 2, 6, note = "Small print")
        add(BEN, tShirt, 1, 4, note = "Blue")
        copy(shirt)
        assertEquals(listOf(Triple(3, 6, "Blue\nSmall print")), counts(BEN))
    }

    @Test
    fun aRemovedLineComesBackWithoutItsOldNumbersAndNote() = runTest {
        val shirt = add(ANNA, tShirt, 2, 3)
        val old = add(BEN, tShirt, 7, 9, note = "Old note")
        catalogue.removeItem(FixedIds.inventoryItem(BEN, tShirt.key), summer68)
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts(BEN))

        copy(shirt)

        assertEquals(listOf(Triple(2, 3, null)), counts(BEN))
        assertEquals(old, wardrobe(BEN).lines.single().id)
    }

    /** The other parent's phone, after the sync of WP-9: the same IDs are the same rows. */
    @Test
    fun anOwnItemThatIsCopiedAgainIsNotDoubled() = runTest {
        val cape = addCape(ANNA)
        copy(cape)
        // Also if Ben's parents have changed its name since.
        catalogue.renameItem(clothing(BEN).single().line.itemId, "Red cape")
        copy(cape)

        val bens = wardrobe(BEN)
        assertEquals(1, bens.items.size)
        assertEquals(1, bens.categories.size)
        assertEquals(1, bens.lines.size)
    }

    @Test
    fun whatTheOtherParentChangedSinceThePreviewCounts() = runTest {
        val shirt = add(ANNA, tShirt, 2, 3)
        val cardigans = add(ANNA, cardigan, 1, 1)
        // The selection was made before these.
        inventory.changeHave(shirt, 1)
        catalogue.removeItem(FixedIds.inventoryItem(ANNA, cardigan.key), summer68)

        assertEquals(1, copy(shirt, cardigans).plan.lines.size)
        assertEquals(listOf(Triple(3, 3, null)), counts(BEN))
    }

    @Test
    fun nothingHappensWithoutASelectionOrAReceiver() = runTest {
        val shirt = add(ANNA, tShirt, 2, 3)
        assertNull(transfers.transfer(ANNA, BEN, emptySet(), TransferMode.MOVE))
        assertNull(transfers.transfer(ANNA, "nobody", setOf(shirt), TransferMode.MOVE))
        children.archive(BEN)
        assertNull(transfers.transfer(ANNA, BEN, setOf(shirt), TransferMode.MOVE))

        assertEquals(listOf(Triple(2, 3, null)), counts(ANNA))
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts(BEN))
        assertEquals(emptyList<InventoryTransferEntity>(), history())
    }

    @Test
    fun undoingACopyTakesEverythingAwayAgain() = runTest {
        val cape = addCape(ANNA)
        val shirt = add(ANNA, tShirt, 2, 3)
        val annasBefore = wardrobe(ANNA)
        val done = copy(cape, shirt)

        assertEquals(0, transfers.undo(done))

        assertEquals(annasBefore, wardrobe(ANNA))
        assertEquals(Wardrobe(BEN), wardrobe(BEN))
        // Nothing is ever removed from the history.
        assertEquals(1, history().size)
    }

    @Test
    fun undoingAMovePutsBothBack() = runTest {
        val cape = addCape(ANNA)
        val shirt = add(ANNA, tShirt, 2, 6, note = "Small print")
        add(BEN, tShirt, 1, 4, note = "Blue")
        val annasBefore = wardrobe(ANNA)
        val bensBefore = wardrobe(BEN)
        val done = move(cape, shirt)
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts(ANNA))

        assertEquals(0, transfers.undo(done))

        assertEquals(annasBefore, wardrobe(ANNA))
        assertEquals(bensBefore, wardrobe(BEN))
    }

    @Test
    fun theNeutralMarkGoesAlongAndComesBackWithUndo() = runTest {
        val shirt = add(ANNA, tShirt, 2, 6)
        val cardigans = add(ANNA, cardigan, 1, 1)
        val bensCardigans = add(BEN, cardigan, 3, 3)
        catalogue.setNeutral(listOf(shirt, bensCardigans), true)
        suspend fun marks(childId: String) =
            wardrobe(childId).lines.map { it.have to it.neutral.piecesOf(it.have) }.toSet()
        val annasBefore = marks(ANNA)

        val done = move(shirt, cardigans)
        // Anna's cardigan was not neutral, so three of the four together are.
        assertEquals(setOf(2 to 2, 4 to 3), marks(BEN))

        assertEquals(0, transfers.undo(done))
        assertEquals(setOf(3 to 3), marks(BEN))
        assertEquals(annasBefore, marks(ANNA))
    }

    /** XFER-08: from a girl to a boy. */
    @Test
    fun onlyTheNeutralPiecesAreMovedAndTheOthersStay() = runTest {
        val shirt = add(ANNA, tShirt, 4, 6, note = "Small print")
        val cardigans = add(ANNA, cardigan, 1, 1)
        catalogue.setNeutralPieces(shirt, 3)
        catalogue.setNeutral(listOf(cardigans), true)
        val annasBefore = wardrobe(ANNA)
        suspend fun moveNeutral() = checkNotNull(
            transfers.transfer(ANNA, BEN, setOf(shirt, cardigans), TransferMode.MOVE, neutralOnly = true),
        )

        val done = moveNeutral()
        assertEquals(listOf(Triple(1, 3, "Small print")), counts(ANNA))
        assertEquals(listOf(NeutralMark.None), wardrobe(ANNA).lines.map { it.neutral })
        assertEquals(setOf(Triple(3, 6, "Small print"), Triple(1, 1, null)), counts(BEN).toSet())
        assertEquals(setOf(NeutralMark.All), wardrobe(BEN).lines.map { it.neutral }.toSet())

        assertEquals(0, transfers.undo(done))
        assertEquals(annasBefore, wardrobe(ANNA))
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts(BEN))

        // What stayed was changed since: then the shirts are left where they are.
        val again = moveNeutral()
        inventory.changeHave(shirt, 1)
        assertEquals(1, transfers.undo(again))
        assertEquals(setOf(Triple(2, 3, "Small print"), Triple(1, 1, null)), counts(ANNA).toSet())
        assertEquals(listOf(Triple(3, 6, "Small print")), counts(BEN))
    }

    @Test
    fun copyingTheNeutralPiecesLeavesTheOriginalUnchanged() = runTest {
        val shirt = add(ANNA, tShirt, 4, 6)
        catalogue.setNeutralPieces(shirt, 3)
        val before = wardrobe(ANNA)
        val done = checkNotNull(transfers.transfer(ANNA, BEN, setOf(shirt), TransferMode.COPY, neutralOnly = true))
        assertEquals(before, wardrobe(ANNA))
        assertEquals(listOf(Triple(3, 6, null)), counts(BEN))

        assertEquals(0, transfers.undo(done))
        assertEquals(before, wardrobe(ANNA))
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts(BEN))
    }

    @Test
    fun undoingLeavesALineAloneThatWasChangedSince() = runTest {
        val shirt = add(ANNA, tShirt, 2, 6)
        val cardigans = add(ANNA, cardigan, 1, 1)
        val done = move(shirt, cardigans)
        inventory.changeHave(FixedIds.inventoryLine(FixedIds.inventoryItem(BEN, tShirt.key), "eu68", "SUMMER"), 1)

        assertEquals(1, transfers.undo(done))

        // The shirts stay with Ben only, so that they are not there twice.
        assertEquals(listOf(Triple(3, 6, null)), counts(BEN))
        assertEquals(listOf(Triple(1, 1, null)), counts(ANNA))
    }

    @Test
    fun undoingKeepsACreatedItemThatIsInUseByNow() = runTest {
        val done = copy(addCape(ANNA))
        val item = clothing(BEN).single().line.itemId
        catalogue.addOwn(item, InventoryPlace("eu74", Season.WINTER))

        assertEquals(0, transfers.undo(done))

        val left = clothing(BEN).single()
        assertEquals("eu74", left.line.sizeKey)
        assertEquals("Cape" to "Dressing up", left.itemCustomName to left.categoryCustomName)
    }

    @Test
    fun receiversAreTheOtherChildrenAndEachExpectedBaby() = runTest {
        addChild("archived")
        children.archive("archived")
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("twins", babyCount = 2))
        for (index in 1..2) {
            phone.writer.add(
                phone.tables.children,
                ChildEntity("twin$index", pregnancyId = "twins", babyIndex = index),
            )
        }

        suspend fun receivers(of: String) = transfers.receivers(of).first().map { it.child.id }
        assertEquals(listOf(BEN, "twin1", "twin2"), receivers(ANNA))
        assertEquals(listOf(ANNA, BEN, "twin2"), receivers("twin1"))

        val shirt = add(ANNA, tShirt, 2, 3)
        assertNotNull(transfers.transfer(ANNA, "twin2", setOf(shirt), TransferMode.COPY))
        assertEquals(listOf(Triple(2, 3, null)), counts("twin2"))
        assertEquals(emptyList<Triple<Int, Int, String?>>(), counts("twin1"))

        phone.writer.update(phone.tables.pregnancies, "twins") { it.copy(status = PregnancyStatus.CLOSED) }
        assertEquals(listOf(BEN), receivers(ANNA))
        assertNull(transfers.transfer(ANNA, "twin2", setOf(shirt), TransferMode.COPY))
        // What such a wardrobe holds can still be moved to another child (B11).
        val twins = wardrobe("twin2").lines.map { it.id }.toSet()
        assertNotNull(transfers.transfer("twin2", BEN, twins, TransferMode.MOVE))
        assertEquals(listOf(Triple(2, 3, null)), counts(BEN))
    }

    /** INV-12: shoes go along like clothing, by their shoe size and season. */
    @Test
    fun shoesAreCopiedToASibling() = runTest {
        val wellies = checkNotNull(builtIn.item("shoes.wellies"))
        val boots = add(ANNA, wellies, 1, 2, place = InventoryPlace("shoe_eu24", Season.WINTER), note = "Red")
        add(ANNA, tShirt, 3, 5)

        assertEquals(1, copy(boots).plan.lines.size)

        val bens = inventory.lines(BEN, InventoryKind.SHOES).first().single()
        assertEquals("shoe_eu24" to Season.WINTER, bens.line.sizeKey to bens.line.season)
        assertEquals(Triple(1, 2, "Red"), Triple(bens.line.haveCount, bens.line.wantCount, bens.line.note))
        assertEquals(InventoryKind.SHOES, bens.categoryKind)
        assertEquals(wellies.category.key, bens.categoryBuiltInKey)
        assertTrue(clothing(BEN).isEmpty())
        // A copy: Anna keeps hers.
        assertEquals(1, inventory.lines(ANNA, InventoryKind.SHOES).first().size)
        assertTrue(history().single().scope.contains("shoe_eu24"))
    }
}
