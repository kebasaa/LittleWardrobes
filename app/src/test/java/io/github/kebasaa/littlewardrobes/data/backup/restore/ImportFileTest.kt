package io.github.kebasaa.littlewardrobes.data.backup.restore

import io.github.kebasaa.littlewardrobes.data.backup.export.ExportPaths
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedSettings
import io.github.kebasaa.littlewardrobes.data.backup.export.unzip
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Files that are not what they should be, and imports that do not get to their end: nothing is changed. */
@RunWith(RobolectricTestRunner::class)
class ImportFileTest {
    @get:Rule
    val phones = SyncPhones()

    private val phone by lazy { phones.add("phone") }
    private val target by lazy { ImportPhone(phone) }

    private lateinit var export: ByteArray
    private lateinit var files: Map<String, ByteArray>

    @Before
    fun prepare() {
        runBlocking {
            val old = phones.add("old")
            old.fillHousehold()
            export = old.export()
            files = unzip(export)
            phone.addChild("cara", "Cara", photoAssetId = phone.addPhoto("Cara").id)
            phone.measure("m-cara", "cara")
        }
    }

    /** Whatever happens in [block], the phone is as before. */
    private suspend fun unchanged(block: suspend () -> Unit) {
        val before = target.records()
        block()
        assertEquals(before, target.records())
        assertNull(target.settings)
        assertEquals(emptyList<File>(), target.leftovers())
    }

    private suspend fun assertRefused(expected: ImportProblem, content: ByteArray, what: String = "") {
        unchanged { assertEquals(what, expected, target.problemWith(content)) }
    }

    /** Runs the import of a file that was checked, which has to fail. */
    private suspend fun failureOf(prepared: PreparedImport): Throwable =
        checkNotNull(runCatching { target.importer.run(prepared, false) {} }.exceptionOrNull()) { "It worked" }

    private fun problemOf(failure: Throwable?): ImportProblem? = (failure as? ImportException)?.problem

    /** Else the tests below would prove nothing. */
    @Test
    fun theUnchangedFileIsImported() = runTest {
        assertNull(target.problemWith(files.packed()))
        assertEquals("Anna", phone.child("anna")?.name)
        assertEquals("Cara", phone.child("cara")?.name)
    }

    // Not an export

    @Test
    fun otherFilesAreNoExport() = runTest {
        val extension = "{\"name\": \"Extension\"}".encodeToByteArray()
        val others = mapOf(
            "empty" to ByteArray(0),
            "text" to "Hello, this is a text.".repeat(100).encodeToByteArray(),
            "photos" to zip(mapOf("photo.jpg" to ByteArray(1_000))),
            "empty ZIP" to zip(emptyMap()),
            "source code" to zip(mapOf("README.md" to ByteArray(10), "main.kt" to ByteArray(10))),
            "manifest of something else" to zip(mapOf("manifest.json" to extension)),
        )
        for ((what, content) in others) assertRefused(ImportProblem.NOT_AN_EXPORT, content, what)
    }

    // Damaged or incomplete

    @Test
    fun aFileThatWasCutOffIsRefused() = runTest {
        for (quarters in 1..3) {
            assertRefused(ImportProblem.DAMAGED, export.copyOf(export.size / 4 * quarters), "$quarters quarters")
        }
        assertRefused(ImportProblem.DAMAGED, zip(files - ExportPaths.MANIFEST), "without the manifest")
    }

    /** Where the first file with [path] begins in the ZIP, whose name is right before its content. */
    private fun startOf(path: String): Int {
        val name = path.encodeToByteArray()
        val start = (0..export.size - name.size).first { at -> name.indices.all { export[at + it] == name[it] } }
        return start + name.size
    }

    @Test
    fun aChangedByteIsFound() = runTest {
        for (position in listOf(300, 2_000).map { startOf(ExportPaths.DATABASE) + it }) {
            val changed = export.copyOf().also { it[position] = (it[position] + 1).toByte() }
            assertRefused(ImportProblem.DAMAGED, changed, "at $position")
        }
    }

    @Test
    fun everyFileHasToBeAsTheManifestSays() = runTest {
        val table = ExportPaths.json(Tables.CHILD)
        val database = files.getValue(ExportPaths.DATABASE)
        val changed = database.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertRefused(ImportProblem.DAMAGED, zip(files + (table to "[]".encodeToByteArray())), "another content")
        assertRefused(ImportProblem.DAMAGED, zip(files + (ExportPaths.DATABASE to changed)), "another database")
        assertRefused(ImportProblem.DAMAGED, zip(files - table), "one is missing")
        assertRefused(ImportProblem.DAMAGED, zip(files + ("data/more.txt" to ByteArray(5))), "one more")
    }

    /** Unpacked and packed again by another program: in another order, and with the folders. */
    @Test
    fun theOrderInTheFileDoesNotMatter() = runTest {
        val folders = mapOf("data/" to ByteArray(0), "data/json/" to ByteArray(0))
        val reversed = files.entries.sortedByDescending { it.key }.associate { it.key to it.value }
        assertNull(target.problemWith(zip(folders + reversed)))
        assertEquals("Anna", phone.child("anna")?.name)
    }

    // Made by a newer app

    private fun withManifest(change: (String) -> String): ByteArray {
        val text = files.getValue(ExportPaths.MANIFEST).decodeToString()
        val changed = change(text)
        check(changed != text) { "Nothing was changed" }
        return zip(files + (ExportPaths.MANIFEST to changed.encodeToByteArray()))
    }

    /** Also if the rest has changed in a way that this version cannot read. */
    @Test
    fun aNewerFileIsCalledNewer() = runTest {
        assertRefused(ImportProblem.NEWER, files.packed { it.copy(schemaVersion = 999) }, "schema")
        assertRefused(ImportProblem.NEWER, files.packed { it.copy(formatVersion = 2) }, "format")
        val unreadable = withManifest { text ->
            text.replace("\"formatVersion\": 1", "\"formatVersion\": 2").replace("\"HOUSEHOLD\"", "\"FRIENDS\"")
        }
        assertRefused(ImportProblem.NEWER, unreadable, "unreadable")
    }

    @Test
    fun aManifestThatDoesNotFitIsDamaged() = runTest {
        assertRefused(ImportProblem.DAMAGED, withManifest { it.replace("\"HOUSEHOLD\"", "\"FRIENDS\"") }, "scope")
        assertRefused(ImportProblem.DAMAGED, withManifest { it.dropLast(100) }, "cut off")
        assertRefused(ImportProblem.DAMAGED, files.packed { it.copy(schemaVersion = 1) }, "another version")
        assertRefused(ImportProblem.DAMAGED, files.packed { it.copy(schemaVersion = 0) }, "no version")
    }

    // Made to do harm. The manifest fits in all of these.

    @Test
    fun noPathLeadsOutOfTheFolder() = runTest {
        val paths = listOf(
            "../evil.txt",
            "data/../../evil.txt",
            "/evil.txt",
            "media\\evil.txt",
            "C:/evil.txt",
            "data//evil.txt",
        )
        for (path in paths) {
            assertRefused(ImportProblem.DAMAGED, (files + (path to ByteArray(5))).packed(), path)
        }
        val written = checkNotNull(phone.mediaFolder.parentFile?.parentFile).walk().filter { "evil" in it.name }
        assertEquals(emptyList<File>(), written.toList())
    }

    @Test
    fun aDatabaseThatIsNoneIsNotAnEmptyOne() = runTest {
        val garbage = ByteArray(8_192) { (it * 31).toByte() }
        assertRefused(ImportProblem.DAMAGED, (files + (ExportPaths.DATABASE to garbage)).packed(), "garbage")
        assertRefused(ImportProblem.DAMAGED, (files + (ExportPaths.DATABASE to ByteArray(0))).packed(), "empty")
        val half = files.getValue(ExportPaths.DATABASE).let { it.copyOf(it.size / 2) }
        assertRefused(ImportProblem.DAMAGED, (files + (ExportPaths.DATABASE to half)).packed(), "half")
        assertRefused(ImportProblem.DAMAGED, (files - ExportPaths.DATABASE).packed(), "none")
    }

    @Test
    fun aDatabaseThatDoesNotFitIsRefused() = runTest {
        val changes = mapOf(
            "row missing" to "DELETE FROM Child WHERE id = 'ben'",
            "table missing" to "DROP TABLE SizeOverride",
            "another table" to "CREATE TABLE Evil AS SELECT * FROM Child",
            "trigger" to "CREATE TRIGGER evil AFTER UPDATE ON room_master_table BEGIN DELETE FROM Child; END",
            "view" to "CREATE VIEW evil AS SELECT * FROM Child",
            "no date" to "UPDATE Child SET birthDate = 'yesterday'",
            "no choice" to "UPDATE Child SET gender = 'DRAGON'",
            "no timestamp" to "UPDATE Measurement SET updatedAt = 'now'",
            "photo with another ID" to "UPDATE MediaAsset SET id = 'mine' || rowid",
            "photo without a hash" to "UPDATE MediaAsset SET sha256 = '../../evil' || rowid",
        )
        for ((what, sql) in changes) assertRefused(ImportProblem.DAMAGED, files.withSql(sql).packed(), what)
    }

    /** The clock of this phone would follow it and never come back. */
    @Test
    fun aTimeInTheFarFutureIsRefused() = runTest {
        val end = "ffffffffffff-0000-old"
        val changes = listOf(
            "UPDATE Child SET updatedAt = '$end'",
            "UPDATE Child SET fieldClocks = '{\"name\":\"$end\"}'",
            "UPDATE ChangeLog SET rowId = 'gone', hlc = '$end' WHERE seq = 1",
        )
        for (sql in changes) assertRefused(ImportProblem.DAMAGED, files.withSql(sql).packed(), sql)
        phone.rename("cara", "Carla")
        assertTrue(checkNotNull(phone.child("cara")).sync.updatedAt.wallMillis < 1_000_000)
    }

    /** Some hundred kilobytes that become 300 MB when they are unpacked. */
    @Test
    fun aFileThatGrowsWithoutEndIsRefused() = runTest {
        val packed = ByteArrayOutputStream()
        ZipOutputStream(packed).use { zip ->
            zip.putNextEntry(ZipEntry(ExportPaths.SCHEMA))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("data/zeros"))
            val block = ByteArray(1 shl 20)
            repeat(300) { zip.write(block) }
            zip.closeEntry()
        }
        // A place that does not say how large the file is.
        val source = object : ImportSource {
            override fun size(): Long? = null

            override fun openInput(): InputStream = packed.toByteArray().inputStream()
        }
        unchanged {
            assertEquals(
                ImportProblem.DAMAGED,
                problemOf(runCatching { target.importer.check(source) }.exceptionOrNull()),
            )
        }
    }

    // When it goes wrong on this phone

    @Test
    fun withTooLittleSpaceNothingIsBegun() = runTest {
        target.freeBytes = 1_000
        assertRefused(ImportProblem.NO_SPACE, export)

        target.freeBytes = Long.MAX_VALUE
        val prepared = target.importer.check(MemorySource(export))
        target.freeBytes = RESERVE_BYTES + 5
        unchanged { assertEquals(ImportProblem.NO_SPACE, problemOf(failureOf(prepared))) }
    }

    @Test
    fun aFileThatCannotBeReadIsNotCalledDamaged() = runTest {
        val source = MemorySource(export) { throw IOException("The stick was pulled out") }
        unchanged {
            assertEquals(
                ImportProblem.UNREADABLE,
                problemOf(runCatching { target.importer.check(source) }.exceptionOrNull()),
            )
        }
    }

    /** The file was checked, and then another one was put in its place. */
    @Test
    fun aFileThatChangesInBetweenIsRefused() = runTest {
        val source = MemorySource(export)
        val prepared = target.importer.check(source)
        val photo = files.keys.first { it.startsWith(ExportPaths.MEDIA) }
        source.content = zip(files + (photo to "another".encodeToByteArray()))
        unchanged { assertEquals(ImportProblem.DAMAGED, problemOf(failureOf(prepared))) }
    }

    /** The rows are merged already when this fails. */
    @Test
    fun ifTheDatabaseFailsEverythingIsAsBefore() = runTest {
        val third = phones.add("third")
        third.addChild("dora", "Dora", photoAssetId = third.addPhoto("Dora").id)
        third.db.photoReminderDao().save(PhotoReminderEntity("dora", intervalDays = 30, nextDue = SyncPhone.day))
        val prepared = target.importer.check(MemorySource(third.export()))
        phone.db.openHelper.writableDatabase
            .execSQL("CREATE TRIGGER fail BEFORE INSERT ON PhotoReminder BEGIN SELECT RAISE(ABORT, 'Broken'); END")
        unchanged { failureOf(prepared) }
    }

    /** A folder is where the last photo should go, so the others are in their places when this fails. */
    @Test
    fun ifAPhotoCannotBeStoredTheOthersAreTakenAway() = runTest {
        val last = files.keys.last { it.startsWith(ExportPaths.MEDIA) }.substringAfterLast('/')
        val year = checkNotNull(phone.mediaFiles.find(sha256("Cara".toByteArray()))).parentFile
        val folder = File(year, last)
        assertTrue(folder.mkdirs())
        File(folder, "in the way").writeText("in the way")
        val prepared = target.importer.check(MemorySource(export))
        unchanged { failureOf(prepared) }
    }

    @Test
    fun remindersThatCannotBeStoredDoNotUndoTheImport() = runTest {
        target.onSettings = { throw IOException("Full") }
        val report = target.take(export)
        assertTrue(report.isReminderLost)
        assertEquals("Anna", phone.child("anna")?.name)
        assertEquals(emptyList<File>(), target.leftovers())
    }

    /** The records are stored when the app is ended: the next time, the reminders are taken over. */
    @Test
    fun theRemindersComeAlsoIfTheAppIsEndedBeforeTheyAreStored() = runTest {
        val third = phones.add("third")
        third.addChild("dora", "Dora")
        val settings = ExportedSettings(setOf("dora", "gone"), sizeReminderWeeks = 4, birthRemindersOff = emptySet())
        target.onSettings = { throw NotImplementedError("Ended") }
        val failure = runCatching { target.take(third.export(settings = settings)) }.exceptionOrNull()
        assertTrue("$failure", failure is NotImplementedError)
        assertEquals("Dora", phone.child("dora")?.name)
        assertNull(target.settings)

        target.onSettings = {}
        target.importer.clearUp()
        assertEquals(setOf("dora"), target.settings?.first?.sizeReminderChildIds)
        assertEquals(emptyList<File>(), target.leftovers())
    }

    // Cancelling

    @Test
    fun cancellingTheCheckLeavesNothing() = runTest {
        val stop = Job()
        val source = MemorySource(export) { stop.cancel() }
        unchanged {
            val failure = runCatching { withContext(stop) { target.importer.check(source) } }.exceptionOrNull()
            assertTrue("$failure", failure is CancellationException)
        }
    }

    @Test
    fun cancellingWhileThePhotosAreCopiedLeavesNothing() = runTest {
        val stop = Job()
        val source = MemorySource(export)
        val prepared = target.importer.check(source)
        source.onRead = { stop.cancel() }
        unchanged {
            val failure = runCatching {
                withContext(stop) { target.importer.run(prepared, false) {} }
            }.exceptionOrNull()
            assertTrue("$failure", failure is CancellationException)
        }
    }

    /** It is done completely then, and the result says so. */
    @Test
    fun theLastStepCannotBeCancelled() = runTest {
        val stop = Job()
        val prepared = target.importer.check(MemorySource(export))
        var report: ImportReport? = null
        runCatching {
            withContext(stop) {
                target.importer.run(
                    prepared = prepared,
                    bringBackDeleted = false,
                    onProgress = { if (it.step == ImportProgress.Step.SAVING) stop.cancel() },
                    onDone = { report = it },
                )
            }
        }
        assertEquals(4, report?.counts?.photos)
        assertEquals("Anna", phone.child("anna")?.name)
        assertEquals(emptyList<File>(), target.leftovers())
    }

    /** The app was ended after a photo had been put in its place, and before the database knew it. */
    @Test
    fun anInterruptedImportIsClearedUp() = runTest {
        val before = target.records()
        val own = sha256("Cara".toByteArray())
        val foreign = sha256("photo of Anna".toByteArray())
        val photo = phone.mediaFiles.newTemporary().also { it.writeText("photo of Anna") }
        phone.mediaFiles.store(photo, foreign, "image/jpeg")
        target.placing.writeText("$foreign\n$own\n")
        val folder = File(checkNotNull(phone.mediaFolder.parentFile), "import").apply { mkdirs() }
        File(folder, "data.sqlite").writeText("half")

        target.importer.clearUp()
        assertEquals(before, target.records())
        assertEquals(emptyList<File>(), target.leftovers())
        assertNotNull(phone.mediaFiles.find(own))
    }
}
