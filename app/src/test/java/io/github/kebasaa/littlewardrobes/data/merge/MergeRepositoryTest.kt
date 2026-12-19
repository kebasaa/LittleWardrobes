package io.github.kebasaa.littlewardrobes.data.merge

import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.util.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Phones that sync with each other (work_plan.md B8). How one row is merged is in `RowMergeTest`. */
@RunWith(RobolectricTestRunner::class)
class MergeRepositoryTest {
    @get:Rule
    val phones = SyncPhones()

    private val a by lazy { phones.add("a") }
    private val b by lazy { phones.add("b") }
    private val c by lazy { phones.add("c") }

    private fun SyncPhone.later(): SyncPhone = phones.later(this)

    /** All rows are the same, also the removed ones, with all timestamps. */
    private suspend fun assertSame(vararg phones: SyncPhone) {
        val rows = phones.first().rows()
        phones.drop(1).forEach { assertEquals(rows, it.rows()) }
    }

    @Test
    fun whatBothPhonesChangedArrivesOnBoth() = runTest {
        a.addChild("anna", "Anna")
        sync(a, b)
        val measurement = a.later().measure("m", "anna")
        b.later().rename("anna", "Annie")
        sync(a, b)

        assertSame(a, b)
        assertEquals("Annie", a.child("anna")?.name)
        assertEquals(measurement, b.db.measurementDao().findById("m"))
        assertEquals(0, a.conflicts().size + b.conflicts().size)
    }

    @Test
    fun theChangeLogSaysWhoMadeTheChange() = runTest {
        a.addChild("anna", "Anna")
        a.later().rename("anna", "Annie")
        sync(a, b)

        val entries = b.log().filter { it.rowId == "anna" }
        assertEquals(listOf("a" to a.log().last().hlc), entries.map { it.originDevice to it.hlc })
        // A change that is made now is later, although the clock of this phone is behind.
        b.rename("anna", "Ann")
        assertTrue(b.log().last().hlc > entries.single().hlc)
    }

    @Test
    fun aValueThatLostIsKeptForTheUser() = runTest {
        a.addChild("anna", "Anna")
        sync(a, b)
        a.later().rename("anna", "Annie")
        val lost = a.log().last().hlc
        b.later().rename("anna", "Ann")
        sync(a, b)

        assertSame(a, b)
        assertEquals("Ann", a.child("anna")?.name)
        // Only on the phone that merged them: when the other one reads the row, nothing is open any more.
        val conflict = (a.conflicts() + b.conflicts()).single()
        assertEquals(listOf(Tables.CHILD, "anna", "name"), listOf(conflict.tableName, conflict.rowId, conflict.field))
        assertEquals("\"Ann\"" to "\"Annie\"", conflict.keptValue to conflict.otherValue)
        assertEquals("a" to lost, conflict.otherDevice to conflict.otherHlc)
    }

    @Test
    fun readingEverythingAgainChangesNothing() = runTest {
        a.addChild("anna", "Anna")
        sync(a, b)
        a.later().rename("anna", "Annie")
        b.later().rename("anna", "Ann")
        syncAll(a, b)
        val before = listOf(a, b).map { Triple(it.rows(), it.log(), it.conflicts()) }

        a.cursors.clear()
        b.cursors.clear()
        val reports = sync(a, b)

        assertEquals(before, listOf(a, b).map { Triple(it.rows(), it.log(), it.conflicts()) })
        assertTrue(reports.all { it == MergeReport(emptyList(), emptyList(), emptyList(), emptyList()) })
    }

    @Test
    fun aThirdPhoneHearsOfEverythingFromAnyOfThem() = runTest {
        a.addChild("anna", "Anna")
        sync(a, b)
        sync(b, c)
        c.later().measure("m", "anna")
        sync(b, c)
        sync(a, b)

        assertNotNull(a.db.measurementDao().findById("m"))
        assertSame(a, b, c)
    }

    // Any history

    private suspend fun change(phone: SyncPhone, random: Random) = with(phone) {
        val child = "child${random.nextInt(2)}"
        val id = "$child-${random.nextInt(3)}"
        when (random.nextInt(9)) {
            0 -> addChild(child, "Name ${random.nextInt(9)}")
            1 -> rename(child, "Name ${random.nextInt(9)}".takeIf { random.nextBoolean() })
            2 -> measure("m-$id", child, random.nextInt(9).toDouble())
            3 -> writer.update(tables.measurements, "m-$id") { it.copy(weightKg = random.nextInt(9).toDouble()) }
            4 -> writer.remove(tables.measurements, "m-$id")
            5 -> writer.restore(tables.measurements, "m-$id")
            6 -> {
                val photo = addPhoto("photo ${random.nextInt(2)}")
                mediaStore.attach(photo.id, Tables.MEASUREMENT, "m-$id", caption = "Caption ${random.nextInt(3)}")
            }
            7 -> db.mediaLinkDao().observeByOwner(Tables.MEASUREMENT, "m-$id").first()
                .firstOrNull()?.let { mediaStore.detach(it.linkId) }
            // As the cleanup does it.
            else -> db.mediaAssetDao().findAll().firstOrNull { !db.mediaAssetDao().isUsed(it.id) }
                ?.let { writer.remove(tables.mediaAssets, it.id) }
        }
    }

    private suspend fun live(random: Random, vararg phones: SyncPhone) {
        phones.first().addChild("child0")
        syncAll(*phones)
        repeat(10) {
            repeat(10) { change(phones[random.nextInt(phones.size)].later(), random) }
            if (random.nextBoolean()) sync(phones[0], phones[1]) else syncAll(*phones)
        }
        syncAll(*phones)
        assertSame(*phones)
        assertEquals(emptyList<String>(), phones.first().db.mediaAssetDao().findRemovedInUse().map { it.id })

        val logs = phones.map { it.log() }
        syncAll(*phones)
        assertEquals(logs, phones.map { it.log() })
    }

    @Test
    fun twoPhonesAlwaysComeToTheSameResult() = runTest { live(Random(1), a, b) }

    @Test
    fun threePhonesAlwaysComeToTheSameResult() = runTest { live(Random(2), a, b, c) }

    // What concerns several rows

    private suspend fun addEvent(phone: SyncPhone) {
        phone.addChild("anna")
        phone.writer.add(
            phone.tables.timelineEvents,
            TimelineEventEntity("event", "anna", SyncPhone.day, TimelineEventType.CHILD_PHOTO),
        )
    }

    private suspend fun captions(phone: SyncPhone): List<String?> =
        phone.db.mediaLinkDao().observeByOwner(Tables.TIMELINE_EVENT, "event").first().map { it.caption }

    @Test
    fun aPhotoThatBothAttachedToTheSameRecordIsThereOnce() = runTest {
        addEvent(a)
        sync(a, b)
        val link = a.later().mediaStore.attach(a.addPhoto("photo").id, Tables.TIMELINE_EVENT, "event", caption = "One")
        b.later().mediaStore.attach(b.addPhoto("photo").id, Tables.TIMELINE_EVENT, "event", caption = "Two")
        syncAll(a, b)

        assertSame(a, b)
        assertEquals(listOf("One"), captions(a))
        val conflict = (a.conflicts() + b.conflicts()).single()
        assertEquals(link.id to "caption", conflict.rowId to conflict.field)
        assertEquals("\"One\"" to "\"Two\"", conflict.keptValue to conflict.otherValue)
    }

    @Test
    fun theOnlyCaptionOfTwoLinksIsKept() = runTest {
        addEvent(a)
        sync(a, b)
        a.later().mediaStore.attach(a.addPhoto("photo").id, Tables.TIMELINE_EVENT, "event")
        b.later().mediaStore.attach(b.addPhoto("photo").id, Tables.TIMELINE_EVENT, "event", caption = "Two")
        syncAll(a, b)

        assertSame(a, b)
        assertEquals(listOf("Two"), captions(b))
        assertEquals(0, a.conflicts().size + b.conflicts().size)
    }

    @Test
    fun aPhotoThatOneParentAttachedTwiceStays() = runTest {
        addEvent(a)
        val photo = a.addPhoto("photo")
        repeat(2) { a.mediaStore.attach(photo.id, Tables.TIMELINE_EVENT, "event") }
        syncAll(a, b)
        assertEquals(2, captions(b).size)
    }

    @Test
    fun aPhotoIsBackIfItIsStillNeeded() = runTest {
        addEvent(a)
        val photo = a.addPhoto("photo")
        sync(a, b)
        a.later().mediaStore.attach(photo.id, Tables.TIMELINE_EVENT, "event")
        b.later().writer.remove(b.tables.mediaAssets, photo.id)
        syncAll(a, b)

        assertSame(a, b)
        assertNull(a.db.mediaAssetDao().findById(photo.id)?.sync?.deletedAt)
        assertEquals(1, captions(b).size)
        assertEquals(0, a.conflicts().size + b.conflicts().size)
    }

    private suspend fun addHats(phone: SyncPhone) = with(phone) {
        addChild("anna")
        writer.add(
            tables.inventoryCategories,
            InventoryCategoryEntity("hats", "anna", InventoryKind.CLOTHING, customName = "Hats"),
        )
        writer.add(
            tables.inventoryItems,
            InventoryItemEntity("hat", "anna", "hats", customName = "Hat", illustrationKey = "hat"),
        )
        writer.add(tables.inventoryLines, InventoryLineEntity("line", "anna", "hat", "eu68", Season.SUMMER))
    }

    /** Otherwise the pieces would be in no list. */
    @Test
    fun anItemIsBackWithAPieceThatTheOtherParentCounted() = runTest {
        addHats(a)
        sync(a, b)
        a.later().writer.transaction {
            a.writer.remove(a.tables.inventoryLines, "line")
            a.writer.remove(a.tables.inventoryItems, "hat")
            a.writer.remove(a.tables.inventoryCategories, "hats")
        }
        b.later().writer.update(b.tables.inventoryLines, "line") { it.copy(haveCount = 3) }
        syncAll(a, b)

        assertSame(a, b)
        assertEquals(3, a.db.inventoryLineDao().findById("line")?.haveCount)
        assertNull(a.db.inventoryLineDao().findById("line")?.sync?.deletedAt)
        assertNull(a.db.inventoryItemDao().findById("hat")?.sync?.deletedAt)
        assertNull(a.db.inventoryCategoryDao().findById("hats")?.sync?.deletedAt)
        assertEquals(setOf("deletedAt"), (a.conflicts() + b.conflicts()).map { it.field }.toSet())
    }

    @Test
    fun theSameMilestoneFromBothHasOneDate() = runTest {
        a.addChild("anna")
        sync(a, b)
        val key = MilestoneRecordEntity.builtInKey("gross.walk_alone")
        val id = FixedIds.milestoneRecord("anna", key)
        val record = MilestoneRecordEntity(id, "anna", key)
        a.later().writer.add(a.tables.milestoneRecords, record.copy(date = SyncPhone.day, notes = "at home"))
        b.later().writer.add(b.tables.milestoneRecords, record.copy(approxAgeMonths = 12, approxAgeMonthsTo = 13))
        syncAll(a, b)

        assertSame(a, b)
        val merged = checkNotNull(a.db.milestoneRecordDao().findById(id))
        assertEquals(listOf(null, 12, 13), listOf(merged.date, merged.approxAgeMonths, merged.approxAgeMonthsTo))
        assertEquals("at home", merged.notes)
        val conflict = (a.conflicts() + b.conflicts()).single()
        assertEquals("achieved", conflict.field)
        assertTrue(conflict.otherValue, conflict.otherValue.contains("2026-09-25"))
    }

    // Pregnancies

    private fun details(vararg names: String?) = PregnancyDetails(babyCount = names.size, names = names.toList())

    @Test
    fun theNameOfABabyThatBothPhonesAddedIsKept() = runTest {
        val id = a.pregnancies.create(details(null)).id
        sync(a, b)
        a.later().pregnancies.update(id, details(null), details(null, "Mia"))
        b.later().pregnancies.update(id, details(null), details(null, null, null))
        syncAll(a, b)

        assertSame(a, b)
        assertEquals("Mia", b.child(FixedIds.expectedBaby(id, 2))?.name)
        val profile = checkNotNull(a.pregnancies.pregnancy(id).first())
        assertEquals(listOf(1, 2, 3), profile.babyNumbers)
    }

    /** The profiles fit the number of babies that counts. */
    @Test
    fun theBabiesAreAlignedWithTheirNumber() = runTest {
        val id = a.pregnancies.create(details(null, null, null)).id
        sync(a, b)
        a.later().pregnancies.update(id, details(null, null, null), details(null))
        b.later().pregnancies.update(id, details(null, null, null), details(null, null))
        syncAll(a, b)

        assertSame(a, b)
        val counted = (1..3).filter { b.child(FixedIds.expectedBaby(id, it))?.archivedAt == null }
        assertEquals(listOf(1, 2), counted)
    }

    @Test
    fun aBirthThatBothEnteredIsOneChild() = runTest {
        val id = a.pregnancies.create(details("Mia")).id
        sync(a, b)
        a.later().pregnancies.recordBirth(id, mapOf(1 to BabyBirth(SyncPhone.day, "Mia", weightG = 3_200)))
        b.later().pregnancies.recordBirth(id, mapOf(1 to BabyBirth(SyncPhone.day, "Mia")))
        syncAll(a, b)

        assertSame(a, b)
        val children = a.db.childDao().observeChildren().first()
        assertEquals(listOf("Mia" to 3_200), children.map { it.name to it.birthWeightG })
        assertEquals(0, a.conflicts().size + b.conflicts().size)
    }

    // What does not fit

    private suspend fun sent(phone: SyncPhone): ChangeBatch = phone.changes.read(0, forDevice = "x")

    @Test
    fun aRowFromANewerAppIsRefusedWithTheWholePart() = runTest {
        a.addChild("anna", "Anna")
        val batch = sent(a)
        val newer = batch.copy(
            rows = batch.rows.map { sent ->
                if (sent.table != Tables.CHILD) {
                    sent
                } else {
                    sent.copy(row = sent.row.copy(fields = sent.row.fields + ("shoes" to JsonPrimitive(24))))
                }
            },
        )
        val failure = runCatching { b.merge.apply(newer) }.exceptionOrNull()
        assertTrue("$failure", failure is SerializationException)
        assertEquals(emptySet<TableRow>(), b.rows())
        assertEquals(0, b.log().size)

        b.merge.apply(batch)
        assertEquals("Anna", b.child("anna")?.name)
    }

    @Test
    fun anUnknownTableIsRefused() = runTest {
        a.addChild("anna")
        val rows = sent(a).rows.map { it.copy(table = "Shoes") }
        val failure = runCatching { b.merge.apply(ChangeBatch(rows, emptyList(), 1, true)) }.exceptionOrNull()
        assertTrue("$failure", failure is IllegalArgumentException)
    }

    @Test
    fun theOwnChangesOfAPhoneAreNotSentBack() = runTest {
        a.addChild("anna")
        assertEquals(emptyList<SentRow>(), a.changes.read(0, forDevice = "a").rows)
        sync(a, b)
        assertEquals(emptyList<SentRow>(), b.changes.read(0, forDevice = "a").rows)
    }
}
