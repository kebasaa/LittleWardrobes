package io.github.kebasaa.littlewardrobes.data.merge

import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Rows from a file, behind which there is no phone (DATA-02). The file is the database of the phone "old". */
@RunWith(RobolectricTestRunner::class)
class ImportTest {
    @get:Rule
    val phones = SyncPhones()

    private val old by lazy { phones.add("old") }
    private val phone by lazy { phones.add("phone") }

    private suspend fun file(): List<TableRow> = MergeRepository.rowsOf(old.db)

    private suspend fun fillOld() {
        old.addChild("anna", "Anna", photoAssetId = old.addPhoto("portrait").id)
        old.addChild("ben", "Ben")
        old.measure("m-anna", "anna")
        old.measure("m-ben", "ben")
        old.writer.remove(old.tables.measurements, "m-ben")
    }

    @Test
    fun anEmptyPhoneHasEverythingAfterwards() = runTest {
        fillOld()
        val report = phone.merge.importRows(file())

        assertEquals(old.rows(), phone.rows())
        // Not the measurement that was removed.
        assertEquals(setOf("anna", "ben", "m-anna"), addedRecords(report))
        assertEquals(0, report.conflicts.size)
        // The changes are still those of the old phone, and another phone can get them from this one.
        assertEquals(setOf("old"), phone.log().map { it.originDevice }.toSet())
        assertEquals(old.rows().size, phone.changes.read(0, forDevice = "other").rows.size)
    }

    /** The phone that made the file has joined another household since. This one stays in its own. */
    @Test
    fun aHouseholdThatTheOtherPhoneLeftStaysHere() = runTest {
        fillOld()
        phone.merge.importRows(file())
        val household = checkNotNull(phone.db.householdDao().findCurrent()).id
        phones.later(old).writer.remove(old.tables.households, household)

        phone.merge.importRows(file())

        assertEquals(household, phone.db.householdDao().findCurrent()?.id)
    }

    private fun addedRecords(report: MergeReport): Set<String> =
        report.added.filter { it.table in listOf(Tables.CHILD, Tables.MEASUREMENT) }.map { it.id }.toSet()

    @Test
    fun thePreviewSaysWhatWillHappenAndWritesNothing() = runTest {
        fillOld()
        phone.merge.importRows(file())
        phones.later(old).rename("anna", "Annie")
        old.rename("ben", "Benno")
        old.measure("m-new", "ben")
        phones.later(phone).rename("anna", "Ann")
        val before = Triple(phone.rows(), phone.log(), phone.conflicts())

        val preview = phone.merge.preview(file())

        assertEquals(before, Triple(phone.rows(), phone.log(), phone.conflicts()))
        assertEquals(listOf(RowKey(Tables.MEASUREMENT, "m-new")), preview.added)
        // Ann stays Ann, so nothing changes there except that the user is asked.
        assertEquals(listOf(RowKey(Tables.CHILD, "ben")), preview.changed)
        assertEquals(listOf("name"), preview.conflicts.map { it.conflict.field })

        assertEquals(preview, phone.merge.importRows(file()))
        assertEquals("Ann", phone.child("anna")?.name)
        assertEquals("Benno", phone.child("ben")?.name)
        val conflict = phone.conflicts().single()
        assertEquals("\"Ann\"" to "\"Annie\"", conflict.keptValue to conflict.otherValue)
    }

    @Test
    fun theSameFileTwiceChangesNothing() = runTest {
        fillOld()
        phone.merge.importRows(file())
        val before = phone.rows() to phone.log()
        assertEquals(MergeReport(emptyList(), emptyList(), emptyList(), emptyList()), phone.merge.importRows(file()))
        assertEquals(before, phone.rows() to phone.log())
    }

    /** An import cannot pair a phone, nor move this one to another household. */
    @Test
    fun devicesAndTheHouseholdAreThoseOfThisPhone() = runTest {
        fillOld()
        val now = Instant.ofEpochMilli(5_000)
        old.writer.add(
            old.tables.devices,
            DeviceEntity("old", "Old phone", certificateFingerprint = "ab", pairedAt = now),
        )
        phone.addChild("cara", "Cara")
        val household = checkNotNull(phone.db.householdDao().findCurrent()).id

        phone.merge.importRows(file())

        val rows = phone.rows()
        assertEquals(0, rows.count { it.table == Tables.DEVICE })
        assertEquals(listOf(household), rows.filter { it.table == Tables.HOUSEHOLD }.map { it.row.id })
        assertEquals(setOf(household), rows.map { it.row.householdId }.toSet())
        assertEquals("Anna", phone.child("anna")?.name)
    }

    // What was deleted for good

    @Test
    fun whatWasDeletedHereComesBackOnlyIfTheUserWantsIt() = runTest {
        fillOld()
        phone.merge.importRows(file())
        val all = phone.rows()
        phones.later(phone).erasure.eraseChild("anna")
        phone.writer.remove(phone.tables.children, "ben")
        val left = phone.rows()

        val report = phone.merge.importRows(file())
        assertEquals(listOf(RowKey(Tables.CHILD, "anna")), report.deletedHere)
        assertEquals(emptySet<String>(), addedRecords(report))
        assertFalse(phone.isStored(Tables.CHILD, "anna"))
        assertFalse(phone.isStored(Tables.MEASUREMENT, "m-anna"))
        // Ben was only removed, which is later than what is in the file.
        assertEquals(left, phone.rows())

        val back = phone.merge.importRows(file(), bringBackDeleted = true)
        assertEquals(listOf(RowKey(Tables.CHILD, "anna")), back.deletedHere)
        assertEquals(setOf("anna", "m-anna"), addedRecords(back))
        assertEquals(all.filter { it.row.id != "ben" }.toSet(), phone.rows().filter { it.row.id != "ben" }.toSet())
    }

    /** A photo that another phone added to the child after it was deleted here, so this one has never had it. */
    @Test
    fun aChildThatStaysAwayLeavesNoPhotoBehind() = runTest {
        fillOld()
        phone.merge.importRows(file())
        phones.later(phone).erasure.eraseChild("anna")
        val forBoth = old.addPhoto("of both children")
        old.mediaStore.attach(old.addPhoto("only of Anna").id, Tables.MEASUREMENT, "m-anna")
        old.mediaStore.attach(forBoth.id, Tables.MEASUREMENT, "m-anna")
        old.measure("m-ben-2", "ben")
        old.mediaStore.attach(forBoth.id, Tables.MEASUREMENT, "m-ben-2")

        phone.merge.importRows(file())
        assertEquals(listOf(forBoth.id), phone.db.mediaAssetDao().findAll().map { it.id })

        phone.merge.importRows(file(), bringBackDeleted = true)
        assertEquals(3, phone.db.mediaAssetDao().findAll().size)
    }

    /** It comes back on this phone, but not on the other one that agreed to the deletion. */
    @Test
    fun whatCameBackFromAFileIsNotForcedOnAnotherPhone() = runTest {
        val other = phones.add("other")
        fillOld()
        phone.merge.importRows(file())
        syncAll(other, phone)
        phones.later(phone).erasure.eraseChild("anna")
        syncAll(other, phone)
        other.questions.delete(ProfileKey(ProfileKind.CHILD, "anna"))
        phone.merge.importRows(file(), bringBackDeleted = true)
        syncAll(other, phone)

        assertNotNull(phone.child("anna"))
        assertEquals(emptyList<DeletionQuestion>(), phone.questions.open.first())
        assertFalse(other.isStored(Tables.CHILD, "anna"))
        assertTrue(other.isStored(Tables.CHILD, "ben"))
    }
}
