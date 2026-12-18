package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDown
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDownAnswers
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANNA = "anna"
private const val BEN = "ben"
private const val BABY = "baby"

/** The suggestions from what is stored, and the answers. The rules are in `HandDownSuggestionsTest`. */
@RunWith(RobolectricTestRunner::class)
class HandDownRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val today = LocalDate.of(2026, 12, 18)

    private lateinit var answers: HandDownAnswerStore
    private lateinit var children: ChildRepository
    private lateinit var catalogue: CatalogueRepository
    private lateinit var inventory: InventoryRepository
    private lateinit var transfers: TransferRepository
    private lateinit var handDowns: HandDownRepository

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val slots = SizeSlots.load(context.assets)
    private val tShirt = checkNotNull(InventoryCatalogueLoader.load(context.assets, slots).item("clothing.t_shirt"))

    @Before
    fun createRepositories() {
        answers = HandDownAnswerStore.create(context)
        children = ChildRepository(phone.db, phone.tables, phone.writer)
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        catalogue = CatalogueRepository(phone.db, phone.tables, phone.writer, inventory)
        transfers = TransferRepository(
            phone.db,
            phone.tables,
            phone.writer,
            children,
            bornChildren = children.children.map { list -> list.map { ChildProfile(it, picture = null) } },
            today = { today },
        )
        val sizes = SizeRepository(
            database = phone.db,
            tables = phone.tables,
            writer = phone.writer,
            sizeSlots = CompletableDeferred(slots),
            growthReference = CompletableDeferred(GrowthReferenceLoader.load(context.assets)),
            answers = OutgrownAnswerStore.create(context),
        )
        handDowns = HandDownRepository(phone.db, sizes, CompletableDeferred(slots), answers)
        runBlocking {
            addChild(ANNA, LocalDate.of(2023, 1, 10), size = "eu98")
            addChild(BEN, LocalDate.of(2026, 4, 10), size = "eu74")
        }
    }

    private suspend fun addChild(id: String, birthDate: LocalDate, size: String) {
        phone.writer.add(phone.tables.children, ChildEntity(id, name = id, birthDate = birthDate))
        phone.writer.add(phone.tables.clothingSizeRecords, ClothingSizeRecordEntity("size-$id", id, today, size))
    }

    /** Returns the ID of the line. */
    private suspend fun addShirts(childId: String, sizeKey: String, have: Int): String {
        val line = catalogue.addBuiltIn(childId, tShirt, InventoryPlace(sizeKey, Season.SUMMER), want = 5)
        inventory.changeHave(line.id, have)
        return line.id
    }

    /** Size and pieces of each suggestion. */
    private suspend fun offers(childId: String = BEN): List<Pair<String, Int>> =
        handDowns.offers(childId, today).first().map { it.size.key to it.pieces }

    private val from74 = HandDown(ANNA, BEN, "eu74")

    @Test
    fun theClothesOfAnOlderSiblingAreSuggested() = runBlocking {
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        addShirts(ANNA, "eu74", 4)
        addShirts(ANNA, "eu80", 0)
        addShirts(ANNA, "eu98", 6)

        val offer = handDowns.offers(BEN, today).first().single()
        assertEquals(from74, offer.handDown)
        assertEquals(listOf(ANNA, BEN), listOf(offer.from.name, offer.to.name))
        assertEquals(slots["eu74"] to 4, offer.size to offer.pieces)
        assertEquals(emptyList<Pair<String, Int>>(), offers(ANNA))
        assertEquals(emptyList<Pair<String, Int>>(), offers("nobody"))
    }

    /** XFER-08. The rule for every pair is in `HandDownSuggestionsTest`. */
    @Test
    fun aBoyGetsOnlyWhatIsNeutralFromAGirl() = runBlocking {
        val line = addShirts(ANNA, "eu74", 4)
        phone.writer.update(phone.tables.children, ANNA) { it.copy(gender = Gender.GIRL) }
        phone.writer.update(phone.tables.children, BEN) { it.copy(gender = Gender.BOY) }
        assertEquals(emptyList<Pair<String, Int>>(), offers())

        catalogue.setNeutral(listOf(line), true)
        assertEquals(listOf("eu74" to 4), offers())
        assertEquals(listOf(line), handDowns.offers(BEN, today).first().single().lineIds)
    }

    /** XFER-08: if only some pieces are neutral, the boy gets those and the others stay with the girl. */
    @Test
    fun onlyTheNeutralPiecesAreOfferedAndMoved() = runBlocking {
        val line = addShirts(ANNA, "eu74", 4)
        phone.writer.update(phone.tables.children, ANNA) { it.copy(gender = Gender.GIRL) }
        phone.writer.update(phone.tables.children, BEN) { it.copy(gender = Gender.BOY) }
        catalogue.setNeutralPieces(line, 3)

        val offer = handDowns.offers(BEN, today).first().single()
        assertEquals(3 to true, offer.pieces to offer.neutralOnly)

        transfers.transfer(ANNA, BEN, offer.lineIds.toSet(), TransferMode.MOVE, offer.neutralOnly)
        suspend fun pieces(childId: String) =
            inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.line.haveCount to it.line.isNeutral }
        assertEquals(listOf(1 to false), pieces(ANNA))
        assertEquals(listOf(3 to true), pieces(BEN))
        assertEquals(emptyList<Pair<String, Int>>(), offers())
    }

    /** As the form of the profile saves it. */
    @Test
    fun aChangedGenderCountsAtOnce() = runBlocking {
        addShirts(ANNA, "eu74", 4)
        suspend fun change(childId: String, from: Gender, to: Gender) {
            val before = ChildDetails(birthDate = LocalDate.of(2023, 1, 10), gender = from)
            children.update(childId, before, before.copy(gender = to))
        }
        assertEquals(listOf("eu74" to 4), offers())

        change(ANNA, Gender.NEUTRAL, Gender.GIRL)
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        change(BEN, Gender.NEUTRAL, Gender.GIRL)
        assertEquals(listOf("eu74" to 4), offers())
        change(BEN, Gender.GIRL, Gender.BOY)
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        change(ANNA, Gender.GIRL, Gender.BOY)
        assertEquals(listOf("eu74" to 4), offers())
    }

    /** "Remove the outgrown size?" in Anna's wardrobe (PRED-07). */
    @Test
    fun clothesThatWereRemovedAreNotSuggested() = runBlocking {
        val line = addShirts(ANNA, "eu74", 4)
        assertEquals(listOf("eu74" to 4), offers())
        phone.writer.remove(phone.tables.inventoryLines, line)
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        phone.writer.restore(phone.tables.inventoryLines, line)
        assertEquals(listOf("eu74" to 4), offers())
    }

    @Test
    fun anArchivedChildGivesNothing() = runBlocking {
        addShirts(ANNA, "eu74", 4)
        children.archive(ANNA)
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        children.unarchive(ANNA)
        assertEquals(listOf("eu74" to 4), offers())
    }

    @Test
    fun theBabyOfAClosedPregnancyNeitherGivesNorGets() = runBlocking {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p"))
        phone.writer.add(phone.tables.children, ChildEntity(BABY, pregnancyId = "p", babyIndex = 1))
        addShirts(BEN, "eu56", 3)
        addShirts(BABY, "eu74", 8)
        assertEquals(listOf("eu56" to 3), offers(BABY))
        assertEquals(emptyList<Pair<String, Int>>(), offers())

        phone.writer.update(phone.tables.pregnancies, "p") { it.copy(status = PregnancyStatus.CLOSED) }
        assertEquals(emptyList<Pair<String, Int>>(), offers(BABY))
        assertEquals(emptyList<Pair<String, Int>>(), offers())
    }

    @Test
    fun afterACopyTheClothesComeBackOnlyIfItIsUndone() = runBlocking {
        val line = addShirts(ANNA, "eu74", 4)
        val copy = checkNotNull(transfers.transfer(ANNA, BEN, setOf(line), TransferMode.COPY))
        assertEquals(emptyList<Pair<String, Int>>(), offers())

        transfers.undo(copy)
        handDowns.onUndone(copy)
        assertEquals(listOf("eu74" to 4), offers())
    }

    @Test
    fun afterAMoveTheClothesComeBackOnlyIfItIsUndone() = runBlocking {
        val line = addShirts(ANNA, "eu74", 4)
        val move = checkNotNull(transfers.transfer(ANNA, BEN, setOf(line), TransferMode.MOVE))
        assertEquals(emptyList<Pair<String, Int>>(), offers())

        transfers.undo(move)
        handDowns.onUndone(move)
        assertEquals(listOf("eu74" to 4), offers())
    }

    @Test
    fun theAnswersAreKept() = runBlocking {
        addShirts(ANNA, "eu74", 4)
        assertEquals(HandDownAnswers(), answers.answers.first())

        handDowns.postpone(from74, today)
        assertEquals(HandDownAnswers(later = mapOf(from74 to today)), answers.answers.first())
        assertEquals(emptyList<Pair<String, Int>>(), offers())
        assertEquals(1, handDowns.offers(BEN, today.plusDays(14)).first().size)

        handDowns.dismiss(from74)
        assertEquals(setOf(from74), answers.answers.first().dismissed)
        assertEquals(emptyList<HandDownOffer>(), handDowns.offers(BEN, today.plusDays(14)).first())
    }
}
