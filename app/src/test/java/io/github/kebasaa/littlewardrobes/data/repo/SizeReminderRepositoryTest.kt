package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANNA = "anna"
private const val BEN = "ben"

/** The reminders with real children and the real estimate. What is news is tested in CheckSizesTest. */
@RunWith(RobolectricTestRunner::class)
class SizeReminderRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var sizes: SizeRepository
    private lateinit var inventory: InventoryRepository
    private lateinit var reminders: SizeReminderRepository

    private val birth = LocalDate.of(2025, 1, 10)

    /** Anna is 10 months old and wears size 74. */
    private val today = LocalDate.of(2025, 11, 10)

    /** So tall that she needs size 80 in a few days. */
    private val almost80 = 73.9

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
        inventory = InventoryRepository(phone.db, phone.tables, phone.writer)
        reminders = SizeReminderRepository(
            store = SizeReminderStore.create(context),
            children = ChildRepository(phone.db, phone.tables, phone.writer),
            sizes = sizes,
            inventory = inventory,
        )
    }

    private suspend fun addChild(id: String, heightCm: Double) {
        phone.writer.add(phone.tables.children, ChildEntity(id, birthDate = birth, gender = Gender.GIRL))
        phone.writer.add(phone.tables.measurements, MeasurementEntity("m-$id", id, today, heightCm = heightCm))
    }

    private suspend fun active(): Set<String> = reminders.active.first()

    /** "Done when" of WP-6.3: off, whatever there would be to say. */
    @Test
    fun allAreOffUntilTheParentsTurnOneOn() = runBlocking {
        addChild(ANNA, almost80)
        assertEquals(SizeReminderSettings(childIds = emptySet(), warningWeeks = 6), reminders.settings.first())
        assertEquals(emptySet<String>(), active())
        assertEquals(emptyList<SizeReminder>(), reminders.takeDue(today))

        // Nothing was used up meanwhile.
        reminders.setOn(ANNA, true)
        assertEquals(setOf(ANNA), active())
        assertEquals(listOf(SizeReminder(ANNA, "eu80", missing = 0)), reminders.takeDue(today))
        assertEquals(emptyList<SizeReminder>(), reminders.takeDue(today.plusDays(1)))
    }

    /** Every morning for eight months, without a new measurement. */
    @Test
    fun eachSizeIsReportedOnTheDayItEntersTheWindow() = runBlocking {
        addChild(ANNA, 71.5)
        reminders.setOn(ANNA, true)
        val lastDay = today.plusDays(240)
        val expected = checkNotNull(sizes.status(ANNA, today).first()?.prediction).upcoming
            .map { maxOf(today, it.from.minusWeeks(6)) to it.sizeKey }
            .filter { (day, _) -> !day.isAfter(lastDay) }
        assertTrue("$expected", expected.size >= 2)

        val shown = mutableListOf<Pair<LocalDate, String>>()
        var day = today
        while (!day.isAfter(lastDay)) {
            reminders.takeDue(day).forEach { shown += day to it.sizeKey }
            day = day.plusDays(1)
        }
        assertEquals(expected, shown)
    }

    @Test
    fun theWindowIsChangedWithinItsLimits() = runBlocking {
        addChild(ANNA, 71.5)
        reminders.setOn(ANNA, true)
        suspend fun weeks(): Int = reminders.settings.first().warningWeeks

        reminders.changeWarningWeeks(2)
        assertEquals(8, weeks())
        repeat(10) { reminders.changeWarningWeeks(2) }
        assertEquals(12, weeks())
        repeat(10) { reminders.changeWarningWeeks(-2) }
        assertEquals(2, weeks())

        val from = checkNotNull(sizes.status(ANNA, today).first()?.prediction?.next).from
        assertEquals(emptyList<SizeReminder>(), reminders.takeDue(from.minusDays(15)))
        assertEquals(1, reminders.takeDue(from.minusDays(14)).size)
    }

    @Test
    fun whatIsStillNeededIsAddedUpOverTheSeasons() = runBlocking {
        addChild(ANNA, almost80)
        phone.writer.add(
            phone.tables.inventoryCategories,
            InventoryCategoryEntity("tops", ANNA, InventoryKind.CLOTHING),
        )
        val shirt = phone.writer.add(
            phone.tables.inventoryItems,
            InventoryItemEntity("shirt", ANNA, "tops", illustrationKey = "ill_shirt"),
        )
        inventory.addLine(shirt, "eu80", Season.WINTER, have = 1, want = 3)
        inventory.addLine(shirt, "eu80", Season.SUMMER, have = 0, want = 1)
        inventory.addLine(shirt, "eu86", Season.SUMMER, have = 0, want = 9)
        reminders.setOn(ANNA, true)
        assertEquals(listOf(SizeReminder(ANNA, "eu80", missing = 3)), reminders.takeDue(today))
    }

    @Test
    fun itIsOnForEachChildAloneAndRepeatsNothingWhenTurnedOnAgain() = runBlocking {
        addChild(ANNA, almost80)
        addChild(BEN, almost80)
        reminders.setOn(BEN, true)
        assertEquals(listOf(BEN), reminders.takeDue(today).map { it.childId })
        reminders.setOn(BEN, false)
        assertEquals(emptySet<String>(), active())
        reminders.setOn(BEN, true)
        reminders.setOn(ANNA, true)
        assertEquals(listOf(ANNA), reminders.takeDue(today.plusDays(1)).map { it.childId })
    }

    /** PREG-11: nothing for a child whose birth was undone, which is an expected baby again. */
    @Test
    fun onlyChildrenThatAreListedCount() = runBlocking {
        addChild(ANNA, almost80)
        reminders.setOn(ANNA, true)

        phone.writer.update(phone.tables.children, ANNA) { it.copy(birthDate = null) }
        assertEquals(emptySet<String>(), active())
        assertEquals(emptyList<SizeReminder>(), reminders.takeDue(today))

        phone.writer.update(phone.tables.children, ANNA) {
            it.copy(birthDate = birth, archivedAt = Instant.ofEpochMilli(5))
        }
        assertEquals(emptySet<String>(), active())
        assertEquals(emptyList<SizeReminder>(), reminders.takeDue(today))

        // Back again, it goes on.
        phone.writer.update(phone.tables.children, ANNA) { it.copy(archivedAt = null) }
        assertEquals(setOf(ANNA), active())
        assertEquals(1, reminders.takeDue(today).size)
    }
}
