package io.github.kebasaa.littlewardrobes.data.backup.restore

import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedSettings
import io.github.kebasaa.littlewardrobes.data.backup.export.unzip
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.goBackToVersion1
import io.github.kebasaa.littlewardrobes.data.merge.DeletionQuestion
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.merge.TableRow
import io.github.kebasaa.littlewardrobes.data.merge.sync
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * From the export of one phone into another (DATA-02, DATA-06): an empty one, one with its own records, and the same
 * one later. What happens with files that do not fit is in `ImportFileTest`.
 */
@RunWith(RobolectricTestRunner::class)
class ImporterTest {
    @get:Rule
    val phones = SyncPhones()

    private val old by lazy { phones.add("old") }
    private val phone by lazy { phones.add("phone") }
    private val target by lazy { ImportPhone(phone) }

    private val anna = ProfileKey(ProfileKind.CHILD, "anna")
    private val day = SyncPhone.day

    private fun SyncPhone.later(): SyncPhone = phones.later(this)

    private fun names(profiles: List<ImportedProfile>): List<String> = profiles.flatMap { it.names }

    private suspend fun SyncPhone.ids(table: String): Set<String> =
        rows().filter { it.table == table }.map { it.row.id }.toSet()

    // Into an empty installation

    @Test
    fun theHouseholdIsTheSameAfterwards() = runTest {
        old.fillHousehold()
        val pairedAt = Instant.ofEpochMilli(5_000)
        old.writer.add(old.tables.devices, DeviceEntity("old", "Old phone", "ab", pairedAt = pairedAt))
        val content = old.export()

        val summary = target.check(content)
        assertEquals(ExportScope.Kind.HOUSEHOLD, summary.scope)
        assertEquals(Instant.parse("2026-12-18T09:30:00Z"), summary.exportedAt)
        assertEquals(listOf("Anna", "Ben", "Mia", "Noa"), names(summary.profiles))
        assertTrue(summary.isNewPhone)
        assertEquals(4, summary.counts.photos)
        assertEquals(emptySet<TableRow>(), phone.rows())

        val report = target.take(content)

        // With IDs, clocks and removed rows; only the paired phones stay behind.
        val expected = old.rows().filter { it.table != Tables.DEVICE }.toSet()
        val tables = old.tables.all.map { it.name }.toSet() - Tables.DEVICE
        assertEquals("This test says nothing about the others", tables, expected.map { it.table }.toSet())
        assertEquals(expected, phone.rows())
        assertEquals(ImportPhone(old).files(), target.files())
        assertEquals(setOf("old"), phone.log().map { it.originDevice }.toSet())
        assertEquals(summary.counts, report.counts)
        assertEquals(0, report.counts.changed + report.counts.conflicts + report.counts.missingMedia)
        assertEquals(emptyList<Any>(), target.leftovers())
        // And this phone goes on, with changes that are later than those of the old one.
        val last = expected.maxOf { it.row.updatedAt }
        phone.rename("anna", "Annie")
        assertTrue(checkNotNull(phone.child("anna")).sync.updatedAt > last)
        assertEquals("phone", phone.child("anna")?.sync?.updatedAt?.deviceId)
    }

    /** Every row in the file arrives as it is on the old phone, and none that is not in it. */
    private suspend fun assertSameAsOnOldPhone(content: ByteArray) {
        val manifest = unzip(content).manifest()
        val rows = phone.rows()
        assertEquals(emptySet<TableRow>(), rows - old.rows())
        assertEquals(manifest.tables.sumOf { it.rows }, rows.size)
        val files = ImportPhone(old).files()
        assertEquals(manifest.media.size, target.files().size)
        for ((name, bytes) in target.files()) assertEquals(name, files[name], bytes)
    }

    /** Returns the ID of the first twin. */
    private suspend fun recordBirthOfTwins(pregnancy: String): String {
        old.pregnancies.recordBirth(pregnancy, mapOf(1 to BabyBirth(day, "Mia"), 2 to BabyBirth(day, "Noa")))
        return FixedIds.expectedBaby(pregnancy, 1)
    }

    @Test
    fun oneChildComesWithoutThePregnancy() = runTest {
        val mia = recordBirthOfTwins(old.fillHousehold())
        val content = old.export(ExportScope(ExportScope.Kind.CHILD, mia))
        target.take(content)

        assertSameAsOnOldPhone(content)
        assertEquals(setOf(mia), phone.ids(Tables.CHILD))
        assertEquals(emptySet<String>(), phone.ids(Tables.PREGNANCY))
        assertEquals(emptyMap<String, String>(), target.files())
    }

    @Test
    fun oneChildComesWithThePregnancy() = runTest {
        val pregnancy = old.fillHousehold()
        val mia = recordBirthOfTwins(pregnancy)
        val content = old.export(ExportScope(ExportScope.Kind.CHILD, mia, withPregnancy = true))
        assertEquals(listOf("Mia"), names(target.check(content).profiles))
        target.take(content)

        assertSameAsOnOldPhone(content)
        // The twin is not in the file, so no profile is made up for it.
        assertEquals(setOf(mia), phone.ids(Tables.CHILD))
        assertEquals(setOf(pregnancy), phone.ids(Tables.PREGNANCY))
        assertEquals(setOf("scan"), target.files().values.toSet())
    }

    @Test
    fun aChildWithRecordsOfEveryKindIsTheSame() = runTest {
        old.fillHousehold()
        val content = old.export(ExportScope(ExportScope.Kind.CHILD, "anna"))
        target.take(content)
        assertSameAsOnOldPhone(content)
        assertEquals(setOf("portrait of Anna", "photo of anna"), target.files().values.toSet())
    }

    @Test
    fun aPregnancyIsTheSame() = runTest {
        val pregnancy = old.fillHousehold()
        val content = old.export(ExportScope(ExportScope.Kind.PREGNANCY, pregnancy))
        assertEquals(listOf("Mia", "Noa"), names(target.check(content).profiles))
        target.take(content)
        assertSameAsOnOldPhone(content)
        assertNotNull(phone.pregnancies.pregnancy(pregnancy).first())
    }

    @Test
    fun anEmptyExportIsNothingToImport() = runTest {
        assertTrue(target.check(old.export()).counts.isNothing)
    }

    /** The database in the file is migrated, as the app's own one after an update. */
    @Test
    fun anExportOfAnOlderVersionWorks() = runTest {
        old.fillHousehold()
        // Version 1 had no shoe sizes yet.
        val older = unzip(old.export()).withDatabase { goBackToVersion1(it) }.packed { manifest ->
            manifest.copy(schemaVersion = 1, tables = manifest.tables.filter { it.name != Tables.SHOE_SIZE_RECORD })
        }
        target.take(older)
        assertEquals(old.rows().filter { it.table != Tables.SHOE_SIZE_RECORD }.toSet(), phone.rows())
    }

    // Into an installation with records

    @Test
    fun onlyWhatIsMissingOrNewerIsTaken() = runTest {
        old.fillHousehold()
        target.take(old.export())
        // On the old phone, then on this one.
        old.later().rename("ben", "Benno")
        old.rename("anna", "Anni")
        old.measure("new", "ben", heightCm = 70.0)
        old.mediaStore.attach(old.addPhoto("new photo").id, Tables.MEASUREMENT, "new")
        val content = old.export()
        phone.later().rename("anna", "Annie")
        phone.writer.remove(phone.tables.measurements, "measurement-ben")
        phone.addChild("cara", "Cara")
        val filesBefore = target.files()

        val summary = target.check(content)
        assertFalse(summary.isNewPhone)
        val expected = ImportCounts(added = 1, changed = 1, photos = 1, conflicts = 1)
        assertEquals(expected, summary.counts)
        assertEquals(expected, target.take(content).counts)

        assertEquals("Benno", phone.child("ben")?.name)
        assertEquals("Cara", phone.child("cara")?.name)
        // Changed on both phones: the later one stays, and the other one is not lost.
        assertEquals("Annie", phone.child("anna")?.name)
        assertEquals("\"Anni\"", phone.conflicts().single().otherValue)
        // Removed since, so it stays removed.
        assertNotNull(phone.db.measurementDao().findById("measurement-ben")?.sync?.deletedAt)
        assertEquals(filesBefore + (sha256("new photo".toByteArray()) + ".jpg" to "new photo"), target.files())
    }

    /** An old backup on the phone that made it does not turn back the clock. */
    @Test
    fun whatWasChangedSinceTheExportStays() = runTest {
        phone.fillHousehold()
        val content = phone.export()
        phone.later().rename("anna", "Annie")
        phone.writer.remove(phone.tables.children, "ben")
        val before = target.records()

        val counts = target.check(content).counts
        assertTrue("$counts", counts.isNothing)
        target.take(content)
        assertEquals(before, target.records())
    }

    @Test
    fun theSameFileTwiceChangesNothing() = runTest {
        old.fillHousehold()
        old.db.photoReminderDao().save(PhotoReminderEntity("ben", intervalDays = 30, nextDue = day, enabled = true))
        addConflict(old, "ben")
        old.later().erasure.eraseChild("anna")
        val content = old.export(settings = ExportedSettings(setOf("ben"), 4, emptySet()))
        target.take(content)
        val before = target.records()

        val counts = target.take(content).counts
        assertTrue("$counts", counts.isNothing)
        assertEquals(before, target.records())
        assertEquals(ExportedSettings(emptySet(), 4, emptySet()) to false, target.settings)
    }

    /** The row can be here without its file: not synced yet, or deleted or damaged on the phone. */
    @Test
    fun missingAndDamagedFilesOnThePhoneAreRepaired() = runTest {
        phone.fillHousehold()
        val content = phone.export()
        val files = target.files()
        phone.mediaFolder.walk().filter { it.isFile }.toList().forEachIndexed { index, file ->
            if (index % 2 == 0) file.delete() else file.writeText("cut")
        }
        assertEquals(ImportCounts(photos = 4), target.check(content).counts)
        assertEquals(ImportCounts(photos = 4), target.take(content).counts)
        assertEquals(files, target.files())
    }

    @Test
    fun missingAndDamagedFilesInTheExportAreNamed() = runTest {
        old.addChild("anna", "Anna")
        old.measure("m", "anna")
        for (content in listOf("missing", "damaged", "whole")) {
            old.mediaStore.attach(old.addPhoto(content).id, Tables.MEASUREMENT, "m")
        }
        checkNotNull(old.mediaFiles.find(sha256("missing".toByteArray()))).delete()
        checkNotNull(old.mediaFiles.find(sha256("damaged".toByteArray()))).writeText("something else")

        val content = old.export()
        val expected = target.check(content).counts
        assertEquals(listOf(1, 1, 1), listOf(expected.photos, expected.missingMedia, expected.damagedMedia))
        assertEquals(expected, target.take(content).counts)
        assertEquals(setOf("whole"), target.files().values.toSet())
        // Another export or the sync can still bring them.
        assertEquals(3, phone.db.mediaAssetDao().findAll().size)
    }

    // What was deleted for good

    @Test
    fun aChildDeletedHereComesBackWithItsPhotosIfTheUserWantsIt() = runTest {
        old.fillHousehold()
        val content = old.export()
        target.take(content)
        val all = phone.rows()
        val files = target.files()
        phone.later().erasure.eraseChild("anna")
        val left = target.records()

        val summary = target.check(content)
        assertEquals(listOf("Anna"), names(summary.deletedHere))
        assertTrue("${summary.counts}", summary.counts.isNothing)
        assertEquals(2, summary.countsWithDeleted.photos)

        val away = target.take(content, bringBackDeleted = false)
        assertEquals(listOf("Anna"), names(away.leftOut))
        assertEquals(left, target.records())

        val back = target.take(content, bringBackDeleted = true)
        assertEquals(listOf("Anna"), names(back.broughtBack))
        assertEquals(summary.countsWithDeleted, back.counts)
        assertEquals(all, phone.rows())
        assertEquals(files, target.files())
    }

    /** The new phone takes the place of the old one, and remembers what was deleted there. */
    @Test
    fun whatTheOldPhoneDeletedDoesNotComeBackToANewOne() = runTest {
        val other = phones.add("other")
        old.fillHousehold()
        val older = old.export()
        sync(old, other)
        old.later().erasure.eraseChild("anna")
        target.take(old.export())
        assertNull(phone.child("anna"))

        sync(phone, other)
        assertFalse(phone.isStored(Tables.CHILD, "anna"))
        // The other phone is asked, as if the old one had told it.
        assertNotNull(other.child("anna"))
        assertEquals(listOf(DeletionQuestion(anna, "old")), other.questions.open.first())
        assertEquals(listOf("Anna"), names(target.check(older).deletedHere))
    }

    /** Nothing was deleted on a phone that has its own records, so an import neither deletes nor asks. */
    @Test
    fun whatTheOldPhoneDeletedStaysOnAPhoneThatHasIt() = runTest {
        old.fillHousehold()
        target.take(old.export())
        old.later().erasure.eraseChild("anna")
        val before = target.records()

        val content = old.export()
        assertEquals(emptyList<ImportedProfile>(), target.check(content).deletedHere)
        target.take(content)
        assertEquals(before, target.records())
        assertEquals(emptyList<DeletionQuestion>(), phone.questions.open.first())
    }

    /** "other" has deleted Anna, and the user wanted to keep her: that is still so on the new phone. */
    @Test
    fun anAnsweredQuestionIsNotAskedAgain() = runTest {
        val other = phones.add("other")
        old.fillHousehold()
        sync(old, other)
        other.later().erasure.eraseChild("anna")
        sync(old, other)
        assertEquals(listOf(DeletionQuestion(anna, "other")), old.questions.open.first())
        old.questions.keep(anna)

        target.take(old.export())
        sync(phone, other)
        assertEquals("Anna", phone.child("anna")?.name)
        assertEquals(emptyList<DeletionQuestion>(), phone.questions.open.first())
    }

    // The rest of what only the old phone knew

    private suspend fun addConflict(phone: SyncPhone, childId: String, isResolved: Boolean = false) {
        phone.db.syncConflictDao().insert(
            SyncConflictEntity(
                tableName = Tables.CHILD,
                rowId = childId,
                field = "name",
                keptValue = "\"Kept\"",
                otherValue = "\"Other\"",
                otherDevice = "third",
                otherHlc = Hlc(if (isResolved) 500 else 600, 0, "third"),
                resolvedAt = if (isResolved) Instant.ofEpochMilli(7_000) else null,
            ),
        )
    }

    private suspend fun conflictsOf(phone: SyncPhone): List<SyncConflictEntity> =
        phone.db.syncConflictDao().findAll().map { it.copy(id = 0) }

    @Test
    fun aNewPhoneTakesOverTheRemindersAndTheOpenQuestions() = runTest {
        val pregnancy = old.fillHousehold()
        val reminder = PhotoReminderEntity("anna", intervalDays = 30, nextDue = day, enabled = true)
        old.db.photoReminderDao().save(reminder)
        addConflict(old, "ben")
        addConflict(old, "ben", isResolved = true)
        val settings = ExportedSettings(setOf("anna", "gone"), 4, setOf(pregnancy, "gone"))

        val report = target.take(old.export(settings = settings))

        assertEquals(listOf(reminder), phone.db.photoReminderDao().findAll())
        assertEquals(ExportedSettings(setOf("anna"), 4, setOf(pregnancy)) to true, target.settings)
        assertEquals(conflictsOf(old), conflictsOf(phone))
        assertEquals(1, report.counts.conflicts)
        assertTrue(report.photoReminders)
        assertTrue(report.sizeReminders)
    }

    /** For Ben, who is here already, this phone has decided itself. Anna is new. */
    @Test
    fun aPhoneWithRecordsKeepsItsOwnChoices() = runTest {
        old.addChild("ben", "Ben")
        target.take(old.export())
        old.addChild("anna", "Anna")
        for (child in listOf("anna", "ben")) {
            old.db.photoReminderDao().save(PhotoReminderEntity(child, intervalDays = 30, nextDue = day))
        }
        addConflict(old, "ben")
        addConflict(old, "ben", isResolved = true)

        target.take(old.export(settings = ExportedSettings(setOf("anna", "ben"), 4, emptySet())))

        assertEquals(listOf("anna"), phone.db.photoReminderDao().findAll().map { it.childId })
        assertEquals(ExportedSettings(setOf("anna"), 4, emptySet()) to false, target.settings)
        // Only the open question, which would be lost otherwise.
        assertEquals(listOf<Instant?>(null), conflictsOf(phone).map { it.resolvedAt })
    }

    /** A parent has entered the name again since: an older file does not bring the question back. */
    @Test
    fun aQuestionThatWasDecidedSinceTheExportIsNotAsked() = runTest {
        old.addChild("ben", "Ben")
        addConflict(old, "ben")
        val export = old.export()
        sync(old, phone)
        phone.later().writer.update(phone.tables.children, "ben") { it.copy(name = "Benno") }

        val report = target.take(export)
        assertEquals("Benno", phone.child("ben")?.name)
        assertEquals(emptyList<SyncConflictEntity>(), conflictsOf(phone))
        assertEquals(0, report.counts.conflicts)
    }
}
