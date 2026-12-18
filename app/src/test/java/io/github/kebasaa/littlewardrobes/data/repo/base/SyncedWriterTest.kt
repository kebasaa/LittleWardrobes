package io.github.kebasaa.littlewardrobes.data.repo.base

import androidx.room.Room
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeHlcStore
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeWallClock
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The base helper against a real Room database ([TestDatabase]). */
@RunWith(RobolectricTestRunner::class)
class SyncedWriterTest {
    /** One phone with its own database and clock. */
    private class Phone(deviceId: String, now: Long) {
        val db: TestDatabase =
            Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), TestDatabase::class.java).build()
        val wall = FakeWallClock(now)
        val store = TestSyncStore(db)
        val writer = SyncedWriter(store, HlcClock({ deviceId }, wall, FakeHlcStore()))
        val lines = SyncedTable("TestLine", db.lines(), TestLine.serializer())

        suspend fun line(id: String): TestLine = checkNotNull(db.lines().findById(id))
    }

    private val phones = mutableListOf<Phone>()
    private val phone = newPhone("a")

    private fun newPhone(deviceId: String, now: Long = 1_000) =
        Phone(deviceId, now).also { phones += it }

    @After
    fun closeDatabases() {
        phones.forEach { it.db.close() }
    }

    @Test
    fun addStampsTheRowAndAllItsFields() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1", wantCount = 3))

        val now = Hlc(1_000, 0, "a")
        val expected = SyncMeta(
            householdId = "household",
            createdAt = now,
            updatedAt = now,
            updatedBy = "a",
            deletedAt = null,
            fieldClocks = mapOf("haveCount" to now, "wantCount" to now, "note" to now, "deletedAt" to now),
        )
        assertEquals(TestLine("1", wantCount = 3, sync = expected), added)
        assertEquals(added, phone.line("1"))
        assertEquals(listOf(TestChange(1, "TestLine", "1", "a", now)), phone.db.changes().all())
    }

    @Test
    fun theHouseholdRowIsItsOwnHousehold() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("h"), householdId = "h")
        assertEquals("h", added.sync.householdId)
    }

    @Test
    fun updateMovesOnlyTheClocksOfChangedFields() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1", haveCount = 1, note = "red"))
        phone.wall.now = 2_000
        val updated = phone.writer.update(phone.lines, "1") { it.copy(haveCount = it.haveCount + 1, note = null) }

        val now = Hlc(2_000, 0, "a")
        assertEquals(
            TestLine(
                id = "1",
                haveCount = 2,
                sync = added.sync.copy(
                    updatedAt = now,
                    fieldClocks = added.sync.fieldClocks + mapOf("haveCount" to now, "note" to now),
                ),
            ),
            updated,
        )
        assertEquals(updated, phone.line("1"))
        assertEquals(listOf(added.sync.updatedAt, now), phone.db.changes().all().map { it.hlc })
    }

    @Test
    fun updateWithoutAChangeWritesNothing() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1"))
        phone.wall.now = 2_000

        assertEquals(added, phone.writer.update(phone.lines, "1") { it.copy(haveCount = 0) })
        assertEquals(added, phone.line("1"))
        assertEquals(1, phone.db.changes().all().size)
    }

    @Test
    fun updateNeedsALiveRow() = runTest {
        phone.writer.add(phone.lines, TestLine("1"))
        phone.writer.remove(phone.lines, "1")

        assertNull(phone.writer.update(phone.lines, "1") { it.copy(haveCount = 5) })
        assertNull(phone.writer.update(phone.lines, "unknown") { it.copy(haveCount = 5) })
        assertEquals(0, phone.line("1").haveCount)
        assertEquals(2, phone.db.changes().all().size)
    }

    @Test
    fun removeKeepsTheRow() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1", haveCount = 4))
        phone.wall.now = 2_000
        assertTrue(phone.writer.remove(phone.lines, "1"))

        val now = Hlc(2_000, 0, "a")
        val expected = added.copy(
            sync = added.sync.copy(
                updatedAt = now,
                deletedAt = now,
                fieldClocks = added.sync.fieldClocks + ("deletedAt" to now),
            ),
        )
        assertEquals(listOf(expected), phone.db.lines().all())
        assertEquals(emptyList<TestLine>(), phone.db.lines().live())
        assertEquals(2, phone.db.changes().all().size)

        // A second time, there is nothing left to remove.
        assertFalse(phone.writer.remove(phone.lines, "1"))
        assertFalse(phone.writer.remove(phone.lines, "unknown"))
        assertEquals(2, phone.db.changes().all().size)
    }

    /** Only the entry in the log stays, which the sync reads as "this row was erased" (B8). */
    @Test
    fun eraseDeletesTheRowAlsoARemovedOne() = runTest {
        val kept = phone.writer.add(phone.lines, TestLine("1"))
        phone.writer.add(phone.lines, TestLine("2"))
        phone.writer.add(phone.lines, TestLine("3"))
        phone.writer.remove(phone.lines, "3")
        phone.wall.now = 2_000

        assertTrue(phone.writer.erase(phone.lines, "2"))
        assertTrue(phone.writer.erase(phone.lines, "3"))
        assertEquals(listOf(kept), phone.db.lines().all())
        val changes = phone.db.changes().all()
        assertEquals(listOf("2", "3"), changes.takeLast(2).map { it.rowId })
        assertEquals(listOf(Hlc(2_000, 0, "a"), Hlc(2_000, 1, "a")), changes.takeLast(2).map { it.hlc })

        // There is nothing left to erase.
        assertFalse(phone.writer.erase(phone.lines, "2"))
        assertFalse(phone.writer.erase(phone.lines, "unknown"))
        assertEquals(changes, phone.db.changes().all())
    }

    @Test
    fun addingARemovedRowAgainRevivesIt() = runTest {
        val id = FixedIds.inventoryLine("item", "eu68", "SUMMER")
        val added = phone.writer.add(phone.lines, TestLine(id, haveCount = 4, wantCount = 6))
        phone.writer.remove(phone.lines, id)
        phone.wall.now = 3_000
        val revived = phone.writer.add(phone.lines, TestLine(id, haveCount = 1, wantCount = 6))

        val now = Hlc(3_000, 0, "a")
        val expected = added.copy(
            haveCount = 1,
            sync = added.sync.copy(
                updatedAt = now,
                fieldClocks = added.sync.fieldClocks + mapOf("haveCount" to now, "deletedAt" to now),
            ),
        )
        assertNull(expected.sync.deletedAt)
        assertEquals(expected, revived)
        assertEquals(listOf(expected), phone.db.lines().all())
        assertEquals(3, phone.db.changes().all().size)
    }

    @Test
    fun addingALiveRowAgainLeavesItAlone() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1", haveCount = 4))

        assertEquals(added, phone.writer.add(phone.lines, TestLine("1")))
        assertEquals(listOf(added), phone.db.lines().all())
        assertEquals(1, phone.db.changes().all().size)
    }

    @Test
    fun restoreBringsTheOldValuesBack() = runTest {
        phone.writer.add(phone.lines, TestLine("1", haveCount = 4))
        phone.writer.remove(phone.lines, "1")
        phone.wall.now = 3_000
        val restored = checkNotNull(phone.writer.restore(phone.lines, "1"))

        val now = Hlc(3_000, 0, "a")
        assertEquals(4, restored.haveCount)
        assertNull(restored.sync.deletedAt)
        assertEquals(now, restored.sync.fieldClocks["deletedAt"])
        assertEquals(Hlc(1_000, 0, "a"), restored.sync.fieldClocks["haveCount"])
        assertEquals(listOf(restored), phone.db.lines().live())
        assertNull(phone.writer.restore(phone.lines, "unknown"))
    }

    @Test
    fun aChangeIsLaterThanTheRowEvenIfThePhonesClockIsBehind() = runTest {
        // As left by a merge from a phone whose clock is ahead.
        val ahead = Hlc(9_000, 3, "b")
        val fromB = TestLine(
            id = "1",
            sync = SyncMeta("household", ahead, ahead, "b", null, mapOf("haveCount" to ahead)),
        )
        phone.db.lines().insert(fromB)

        val updated = checkNotNull(phone.writer.update(phone.lines, "1") { it.copy(haveCount = 1) })
        assertEquals(Hlc(9_000, 4, "a"), updated.sync.updatedAt)
        assertEquals("a", updated.sync.updatedBy)
        assertEquals(ahead, updated.sync.createdAt)
    }

    @Test
    fun withoutAChangeLogEntryNothingIsStored() = runTest {
        val added = phone.writer.add(phone.lines, TestLine("1"))
        phone.store.failure = IllegalStateException("disk full")

        assertNotNull(runCatching { phone.writer.add(phone.lines, TestLine("2")) }.exceptionOrNull())
        assertNotNull(
            runCatching { phone.writer.update(phone.lines, "1") { it.copy(haveCount = 1) } }.exceptionOrNull(),
        )
        assertNotNull(runCatching { phone.writer.remove(phone.lines, "1") }.exceptionOrNull())
        assertNotNull(runCatching { phone.writer.erase(phone.lines, "1") }.exceptionOrNull())

        assertEquals(listOf(added), phone.db.lines().all())
        assertEquals(1, phone.db.changes().all().size)
    }

    @Test
    fun aTransactionStoresAllOrNothing() = runTest {
        val failed = runCatching {
            phone.writer.transaction<Unit> {
                phone.writer.add(phone.lines, TestLine("1"))
                phone.writer.add(phone.lines, TestLine("2"))
                error("stop")
            }
        }
        assertNotNull(failed.exceptionOrNull())
        assertEquals(emptyList<TestLine>(), phone.db.lines().all())
        assertEquals(emptyList<TestChange>(), phone.db.changes().all())

        phone.writer.transaction {
            phone.writer.add(phone.lines, TestLine("1"))
            phone.writer.add(phone.lines, TestLine("2"))
        }
        assertEquals(listOf("1", "2"), phone.db.lines().all().map { it.id })
        // Every change has its own timestamp, in the order of the log, also in SQL.
        val changes = phone.db.changes().all()
        assertEquals(2, changes.size)
        assertEquals(changes.drop(1), phone.db.changes().after(changes.first().hlc))
    }

    @Test
    fun twoPhonesAddTheSameLine() = runTest {
        val other = newPhone("b", now = 5_000)
        val here = phone.writer.add(
            phone.lines,
            TestLine(FixedIds.inventoryLine(FixedIds.inventoryItem("child", "bodysuit"), "eu68", "SUMMER")),
        )
        val there = other.writer.add(
            other.lines,
            TestLine(FixedIds.inventoryLine(FixedIds.inventoryItem("child", "bodysuit"), "eu68", "SUMMER")),
        )

        assertEquals(here.id, there.id)
        // Every field has a clock on both sides, so the merge can decide each of them.
        assertEquals(here.sync.fieldClocks.keys, there.sync.fieldClocks.keys)
        assertTrue(here.sync.fieldClocks.values.all { it.deviceId == "a" })
        assertTrue(there.sync.fieldClocks.values.all { it.deviceId == "b" })
    }
}
