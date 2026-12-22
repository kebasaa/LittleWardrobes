package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANNA = "anna"

/** The size in use now, the size "set by you", and the changes after a yes about an outgrown size. */
@RunWith(RobolectricTestRunner::class)
class SizeRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var sizes: SizeRepository
    private lateinit var records: ClothingSizeRepository
    private lateinit var inventory: InventoryRepository

    private val birth = LocalDate.of(2025, 1, 10)

    /** Anna is 10 months old. */
    private val today = LocalDate.of(2025, 11, 10)

    @Before
    fun createRepositories() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        sizes = SizeRepository(
            database = phone.db,
            tables = phone.tables,
            writer = phone.writer,
            sizeSlots = CompletableDeferred(SizeSlots.load(context.assets)),
            growthReference = CompletableDeferred(GrowthReferenceLoader.load(context.assets)),
            answers = OutgrownAnswerStore.create(context),
        )
        records = ClothingSizeRepository(phone.db, phone.tables, phone.writer)
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
    }

    private suspend fun addAnna(birthDate: LocalDate? = birth) {
        phone.writer.add(phone.tables.children, ChildEntity(ANNA, birthDate = birthDate, gender = Gender.GIRL))
    }

    private suspend fun addHeight(date: LocalDate, cm: Double) {
        phone.writer.add(phone.tables.measurements, MeasurementEntity("m-$date", ANNA, date, heightCm = cm))
    }

    private suspend fun status(day: LocalDate = today): SizeStatus? = sizes.status(ANNA, day).first()

    private suspend fun current(day: LocalDate = today): String? = status(day)?.current?.key

    // The status

    @Test
    fun theNewestHeightGivesTheCurrentAndTheNextSize() = runBlocking {
        addAnna()
        addHeight(today.minusMonths(3), 66.0)
        addHeight(today, 71.5)

        val status = checkNotNull(status())
        assertEquals("eu74", status.current.key)
        assertEquals("eu80", status.next?.key)
        assertEquals(SizeBasis.Heights(today, isBirthLength = false), status.prediction?.basis)
        assertFalse(status.isSetByParents)
        assertEquals("eu74", sizes.startingSize(ANNA, today).key)
    }

    @Test
    fun withoutAnythingElseTheAgeCounts() = runBlocking {
        addAnna()
        assertEquals("eu80", current())
        assertEquals(SizeBasis.Age, status()?.prediction?.basis)
    }

    /** Born ten weeks early: 7 months old by the corrected age, 10 by the actual one (GRO-07). */
    @Test
    fun aChildBornEarlyGetsTheSizeOfItsCorrectedAge() = runBlocking {
        val due = birth.plusWeeks(10)
        phone.writer.add(
            phone.tables.children,
            ChildEntity(ANNA, birthDate = birth, gender = Gender.GIRL, dueDate = due),
        )
        val status = checkNotNull(status())
        assertEquals("eu74", status.current.key)
        assertTrue(status.byCorrectedAge)

        phone.writer.update(phone.tables.children, ANNA) { it.copy(correctedAge = false) }
        assertEquals("eu80", current())
        assertFalse(checkNotNull(status()).byCorrectedAge)

        // From the birth on.
        phone.writer.update(phone.tables.children, ANNA) { it.copy(correctedAge = null) }
        assertTrue(checkNotNull(status(birth)).byCorrectedAge)
    }

    /** Without anything recorded: by the actual age it would be 62 at nine weeks, and 56 again on the due date. */
    @Test
    fun theSizeOfAChildBornEarlyDoesNotFallOnTheDueDate() = runBlocking {
        val due = birth.plusWeeks(10)
        phone.writer.add(
            phone.tables.children,
            ChildEntity(ANNA, birthDate = birth, gender = Gender.GIRL, dueDate = due),
        )
        assertEquals("eu50", current(birth))
        assertEquals("eu50", current(due.minusDays(1)))
        assertEquals("eu50", sizes.startingSize(ANNA, due.minusDays(1)).key)
        assertEquals("eu56", current(due))
        assertEquals("eu62", current(due.plusMonths(1)))
        assertNull(status(birth.minusDays(1)))
    }

    /** The size that the parents recorded before the due date is not forgotten on it. */
    @Test
    fun aSizeFromBeforeTheDueDateCountsFromTheDueDateOn() = runBlocking {
        val due = birth.plusWeeks(10)
        phone.writer.add(
            phone.tables.children,
            ChildEntity(ANNA, birthDate = birth, gender = Gender.GIRL, dueDate = due),
        )
        records.create(ANNA, ClothingSizeDetails(due.minusDays(20), "eu56"))
        records.create(ANNA, ClothingSizeDetails(due.minusDays(7), "eu62"))
        for (day in listOf(due.minusDays(7), due.minusDays(1), due, due.plusDays(7))) {
            assertEquals("eu62", current(day))
            assertEquals(SizeBasis.RecordedSize(due.minusDays(7), "eu62"), status(day)?.prediction?.basis)
        }
    }

    /** It goes on from the length at birth, or from the newest height, also from before the due date. */
    @Test
    fun theLengthsFromBeforeTheDueDateCountUntilTheActualAgeDoes() = runBlocking {
        val due = birth.plusWeeks(10)
        phone.writer.add(
            phone.tables.children,
            ChildEntity(ANNA, birthDate = birth, gender = Gender.GIRL, dueDate = due, birthLengthCm = 42.0),
        )
        val atBirth = SizeBasis.Heights(birth, isBirthLength = true)
        assertEquals(atBirth, status(birth)?.prediction?.basis)
        assertEquals("eu50", current(birth))
        // About 52 cm by then.
        assertEquals("eu56", current(due))
        assertEquals(atBirth, status(due)?.prediction?.basis)

        val measured = due.minusWeeks(2)
        addHeight(measured, 46.0)
        assertEquals("eu50", current(measured))
        assertEquals(SizeBasis.Heights(measured, isBirthLength = false), status(due)?.prediction?.basis)
        assertEquals("eu50", current(due))
        // From the second birthday, counted from the due date, only what was measured after it.
        assertEquals(SizeBasis.Age, status(due.plusMonths(30))?.prediction?.basis)
    }

    @Test
    fun aRecordedSizeCountsButNotOneFromANewerVersionOfTheApp() = runBlocking {
        addAnna()
        records.create(ANNA, ClothingSizeDetails(today, "eu86"))
        records.create(ANNA, ClothingSizeDetails(today, "eu999"))
        assertEquals("eu86", current())
        assertEquals(SizeBasis.RecordedSize(today, "eu86"), status()?.prediction?.basis)
    }

    @Test
    fun anExpectedBabyHasNoStatusAndStartsAsANewborn() = runBlocking {
        assertNull("no such child", status())

        addAnna(birthDate = null)
        assertNull(status())
        assertEquals("eu56", sizes.startingSize(ANNA, today).key)

        phone.writer.update(phone.tables.children, ANNA) { it.copy(birthDate = today.plusDays(1)) }
        assertNull(status())
        phone.writer.update(phone.tables.children, ANNA) { it.copy(birthDate = today) }
        assertEquals("eu56", current())
    }

    @Test
    fun aChildTallerThanTheTableGetsTheLargestSize() = runBlocking {
        addAnna(birthDate = LocalDate.of(2010, 1, 10))
        addHeight(today, 181.0)

        val status = checkNotNull(status())
        assertEquals("eu176", status.current.key)
        assertNull(status.next)
        assertNull(status.prediction)
        assertEquals("eu176", sizes.startingSize(ANNA, today).key)
    }

    // The size "set by you"

    @Test
    fun aSizeSetByTheParentsCountsUntilTheyRemoveIt() = runBlocking {
        addAnna()
        addHeight(today, 71.5)
        val first = checkNotNull(sizes.setOverride(ANNA, "eu80", today))
        assertEquals("eu80", current())
        assertTrue(checkNotNull(status()).isSetByParents)
        // Also when the estimate is far ahead of it.
        assertEquals("eu80", current(today.plusYears(1)))
        assertNull("set already", sizes.setOverride(ANNA, "eu80", today))

        // Changing it ends the one before, as a soft delete.
        val second = checkNotNull(sizes.setOverride(ANNA, "eu86", today))
        assertEquals(listOf(first.addedId), second.removedIds)
        assertEquals("eu86", current())
        assertNotNull(phone.db.sizeOverrideDao().findById(checkNotNull(first.addedId))?.sync?.deletedAt)
        sizes.undo(second)
        assertEquals("eu80", current())

        val removed = checkNotNull(sizes.removeOverride(ANNA))
        assertEquals("eu74", current())
        assertNull("nothing left to remove", sizes.removeOverride(ANNA))
        sizes.undo(removed)
        assertEquals("eu80", current())
    }

    @Test
    fun aNewerRecordedSizeEndsTheOneSetByTheParents() = runBlocking {
        addAnna()
        val set = checkNotNull(sizes.setOverride(ANNA, "eu80", today))

        // Worn before that day: it stays.
        records.create(ANNA, ClothingSizeDetails(today.minusDays(1), "eu68"))
        assertEquals("eu80", sizes.currentOverride(ANNA).first()?.sizeKey)

        val recorded = records.create(ANNA, ClothingSizeDetails(today, "eu74"))
        assertNull(sizes.currentOverride(ANNA).first())
        assertEquals("eu74", current())
        assertNotNull(phone.db.sizeOverrideDao().findById(checkNotNull(set.addedId))?.sync?.deletedAt)

        // Removing that record does not bring it back by itself.
        records.remove(recorded.id)
        assertNull(sizes.currentOverride(ANNA).first())
    }

    /** The other phone recorded a size without knowing of the one set here. */
    @Test
    fun theNewerOfTwoPhonesCounts() = runBlocking {
        addAnna()
        suspend fun recordElsewhere(id: String, sizeKey: String) =
            phone.writer.add(phone.tables.clothingSizeRecords, ClothingSizeRecordEntity(id, ANNA, today, sizeKey))

        recordElsewhere("r1", "eu68")
        sizes.setOverride(ANNA, "eu80", today)
        assertEquals("eu80", current())

        recordElsewhere("r2", "eu74")
        assertEquals("eu74", current())
        assertNull(sizes.currentOverride(ANNA).first())
        // It can be set again.
        assertNotNull(sizes.setOverride(ANNA, "eu80", today))
        assertEquals("eu80", current())
    }

    // An outgrown size

    private suspend fun addItem(id: String): InventoryItemEntity {
        phone.writer.add(
            phone.tables.inventoryCategories,
            InventoryCategoryEntity("tops", ANNA, InventoryKind.CLOTHING),
        )
        return phone.writer.add(
            phone.tables.inventoryItems,
            InventoryItemEntity(id, ANNA, "tops", illustrationKey = "ill_$id"),
        )
    }

    /** Every line the parents see: item, size and season, then how many they have and want, and the note. */
    private suspend fun lines(): Map<List<String?>, List<Any?>> =
        inventory.lines(ANNA, InventoryKind.CLOTHING).first().map { it.line }.associate {
            listOf(it.itemId, it.sizeKey, it.season?.name) to listOf(it.haveCount, it.wantCount, it.note)
        }

    private suspend fun stored(line: InventoryLineEntity): InventoryLineEntity =
        checkNotNull(phone.db.inventoryLineDao().findById(line.id))

    @Test
    fun whatIsStillWantedMovesAndTheClothesStay() = runBlocking {
        addAnna()
        val shirt = addItem("shirt")
        val vest = addItem("vest")
        val hat = addItem("hat")
        inventory.addLine(shirt, "eu68", Season.WINTER, have = 2, want = 5, note = "red")
        val wanted = inventory.addLine(vest, "eu68", Season.SUMMER, have = 0, want = 4, note = "soft")
        inventory.addLine(vest, "eu74", Season.SUMMER, have = 1, want = 3, note = "blue")
        // Nothing is wanted of it, and another size is not asked about.
        inventory.addLine(hat, "eu68", Season.WINTER, have = 2, want = 1)
        inventory.addLine(hat, "eu62", Season.WINTER, have = 0, want = 1)
        val before = lines()

        val change = sizes.moveStillNeeded(ANNA, from = "eu68", to = "eu74")

        assertEquals(
            mapOf(
                listOf("shirt", "eu68", "WINTER") to listOf(2, 2, "red"),
                listOf("shirt", "eu74", "WINTER") to listOf(0, 3, "red"),
                // The larger number wanted counts.
                listOf("vest", "eu74", "SUMMER") to listOf(1, 4, "blue\nsoft"),
                listOf("hat", "eu68", "WINTER") to listOf(2, 1, null),
                listOf("hat", "eu62", "WINTER") to listOf(0, 1, null),
            ),
            lines(),
        )
        assertNotNull("a soft delete", stored(wanted).sync.deletedAt)

        sizes.undo(change)
        assertEquals(before, lines())
    }

    /** XFER-08, as between two children. The pieces stay, so only those in the next size count beside a wish. */
    @Test
    fun theNeutralMarkMovesToTheNextSize() = runBlocking {
        addAnna()
        val shirt = addItem("shirt")
        val vest = addItem("vest")
        val hat = addItem("hat")
        val scarf = addItem("scarf")
        suspend fun add(
            item: InventoryItemEntity,
            sizeKey: String,
            isNeutral: Boolean,
            have: Int = 1,
            neutralCount: Int? = null,
        ) {
            val line = inventory.addLine(item, sizeKey, Season.WINTER, have, want = 3)
            phone.writer.update(phone.tables.inventoryLines, line.id) {
                it.copy(isNeutral = isNeutral, neutralCount = neutralCount)
            }
        }
        suspend fun neutral() = inventory.lines(ANNA, InventoryKind.CLOTHING).first().map { it.line }
            .filter { it.isNeutral }
            .map { it.itemId to it.sizeKey }
            .toSet()
        add(shirt, "eu68", isNeutral = true)
        add(vest, "eu68", isNeutral = false)
        add(vest, "eu74", isNeutral = true)
        add(hat, "eu68", isNeutral = false)
        add(hat, "eu74", isNeutral = true, have = 0)
        // Not all of them, so what is still needed is not neutral.
        add(scarf, "eu68", isNeutral = true, have = 2, neutralCount = 1)
        val before = neutral()

        val change = sizes.moveStillNeeded(ANNA, from = "eu68", to = "eu74")
        assertEquals(
            setOf("shirt" to "eu68", "shirt" to "eu74", "vest" to "eu74", "scarf" to "eu68"),
            neutral(),
        )

        sizes.undo(change)
        assertEquals(before, neutral())
    }

    @Test
    fun undoKeepsWhatWasChangedSince() = runBlocking {
        addAnna()
        val shirt = addItem("shirt")
        val old = inventory.addLine(shirt, "eu68", Season.WINTER, have = 2, want = 5)
        val change = sizes.moveStillNeeded(ANNA, from = "eu68", to = "eu74")
        inventory.changeHave(old.id, 1)
        inventory.changeWant(old.id, 7)

        sizes.undo(change)
        assertEquals(mapOf(listOf("shirt", "eu68", "WINTER") to listOf(3, 9, null)), lines())
    }

    @Test
    fun undoKeepsANewLineThatHasPiecesByNow() = runBlocking {
        addAnna()
        val shirt = addItem("shirt")
        inventory.addLine(shirt, "eu68", Season.WINTER, have = 2, want = 5)
        val change = sizes.moveStillNeeded(ANNA, from = "eu68", to = "eu74")
        inventory.changeHave(change.added.single().id, 1)

        sizes.undo(change)
        assertEquals(
            mapOf(
                listOf("shirt", "eu68", "WINTER") to listOf(2, 5, null),
                listOf("shirt", "eu74", "WINTER") to listOf(1, 1, null),
            ),
            lines(),
        )
    }

    @Test
    fun removingASizeIsASoftDeleteOfThatSizeOnly() = runBlocking {
        addAnna()
        val shirt = addItem("shirt")
        val old = inventory.addLine(shirt, "eu68", Season.WINTER, have = 2, want = 2)
        inventory.addLine(shirt, "eu68", Season.SUMMER, have = 1, want = 1)
        inventory.addLine(shirt, "eu74", Season.WINTER, have = 0, want = 2)
        val before = lines()

        val change = sizes.removeSize(ANNA, "eu68")
        assertEquals(setOf(listOf("shirt", "eu74", "WINTER")), lines().keys)
        assertNotNull(stored(old).sync.deletedAt)

        sizes.undo(change)
        assertEquals(before, lines())
    }

    @Test
    fun answersAreKeptForEachChild() = runBlocking {
        assertEquals(emptySet<String>(), sizes.answered(ANNA).first())
        sizes.setAnswered(ANNA, "eu68", true)
        sizes.setAnswered(ANNA, "eu62", true)
        assertEquals(setOf("eu62", "eu68"), sizes.answered(ANNA).first())
        assertEquals(emptySet<String>(), sizes.answered("ben").first())

        sizes.setAnswered(ANNA, "eu68", false)
        assertEquals(setOf("eu62"), sizes.answered(ANNA).first())
    }
}
