package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Whatever happens, no file is left that could be taken for a backup, or the user is told about it. */
@RunWith(RobolectricTestRunner::class)
class ExportRunnerTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val unfinished: File by lazy { File(folder.root, "unfinished") }
    private val media: File by lazy { folder.newFolder("media") }

    /** @param left the target of an export during which the app was ended. */
    private fun newRunner(left: ExportTarget = MemoryTarget()) = ExportRunner(
        exporter = Exporter(
            context = context,
            database = phone.db,
            media = MediaFiles(media, phone.wall),
            sizeSlots = { SizeSlots.load(context.assets) },
            shoeSizes = { ShoeSizes.load(context.assets) },
            settings = { ExportedSettings(emptySet(), sizeReminderWeeks = 4, birthRemindersOff = emptySet()) },
        ),
        unfinished = unfinished,
        targetAt = { address ->
            assertEquals(left.address, address)
            left
        },
        // Starts at once, so that a test that expects nothing need not wait for it.
        coroutineScope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun ExportRunner.result(): ExportState = runBlocking {
        withTimeout(30_000) { state.first { it !is ExportState.Running } }
    }

    /** Large enough that the export is still at it when the first block arrives. */
    private fun addVideo() {
        val content = ByteArray(1_000_000).also { Random(1).nextBytes(it) }
        val store = MediaStore(
            context,
            MediaFiles(media, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        runBlocking { store.importFrom("video/mp4", "video.mp4") { ByteArrayInputStream(content) } }
    }

    @Test
    fun aFinishedExportIsReportedUntilItIsRead() {
        val runner = newRunner()
        val target = MemoryTarget()

        runner.start(ExportScope.Household, target)

        assertEquals(ExportState.Done(ExportReport("export.zip", 0, 0)), runner.result())
        assertTrue(target.looksComplete())
        assertFalse(target.isDeleted)
        assertFalse(target.isAccessKept)
        assertFalse(unfinished.exists())
        runner.dismiss()
        assertEquals(ExportState.Idle, runner.state.value)
    }

    @Test
    fun cancellingDeletesTheFile() {
        addVideo()
        val runner = newRunner()
        val target = MemoryTarget(onWrite = { runner.cancel() })

        runner.start(ExportScope.Household, target)

        val expected = ExportState.Stopped(StopReason.CANCELLED, "export.zip", isFileLeft = false)
        assertEquals(expected, runner.result())
        assertTrue(target.isDeleted)
        // Also before it was deleted, it could not be taken for a whole one.
        assertTrue(target.content.isNotEmpty())
        assertFalse(target.looksComplete())
        assertFalse(unfinished.exists())
    }

    /** Not every app behind the file picker can delete. */
    @Test
    fun theUserIsToldIfAnIncompleteFileIsLeft() {
        val runner = newRunner()

        runner.start(ExportScope.Household, MemoryTarget(room = 0, canDelete = false))

        val expected = ExportState.Stopped(StopReason.WRITING, "export.zip", isFileLeft = true)
        assertEquals(expected, runner.result())
    }

    /** The user may have left the screen before the export failed, and never have seen the result. */
    @Test
    fun theUserIsToldAgainAfterARestartUntilTheResultIsRead() {
        val first = newRunner()
        first.start(ExportScope.Household, MemoryTarget(room = 0, canDelete = false))
        first.result()

        // Without access to the file any more, so its name is only in the note.
        val second = newRunner(MemoryTarget(canDelete = false, name = null))
        second.clearInterrupted()

        val expected = ExportState.Stopped(StopReason.INTERRUPTED, "export.zip", isFileLeft = true)
        assertEquals(expected, second.state.value)
        second.dismiss()
        assertFalse(unfinished.exists())
    }

    /** Android may end the app while its file picker is open: the answer is then the first thing that arrives. */
    @Test
    fun anInterruptedExportIsNotForgottenIfANewOneStartsFirst() {
        unfinished.writeText("old\nold.zip")
        val runner = newRunner(MemoryTarget(canDelete = false, name = null, address = "old"))

        runner.start(ExportScope.Household, MemoryTarget())

        assertTrue(runner.result() is ExportState.Done)
        runner.dismiss()
        val expected = ExportState.Stopped(StopReason.INTERRUPTED, "old.zip", isFileLeft = true)
        assertEquals(expected, runner.state.value)
        runner.dismiss()
        assertEquals(ExportState.Idle, runner.state.value)
    }

    @Test
    fun anotherExportCanFollowAFailedOne() {
        val runner = newRunner()
        runner.start(ExportScope.Household, MemoryTarget(room = 0))
        runner.result()

        runner.start(ExportScope.Household, MemoryTarget())

        assertTrue(runner.result() is ExportState.Done)
    }

    @Test
    fun theFileOfAnInterruptedExportCanBeChosenAgain() {
        val target = MemoryTarget()
        unfinished.writeText(target.address + "\nexport.zip")
        val runner = newRunner(target)

        runner.start(ExportScope.Household, target)

        assertTrue(runner.result() is ExportState.Done)
        assertFalse(target.isDeleted)
        runner.dismiss()
        assertEquals(ExportState.Idle, runner.state.value)
    }

    /** Android may end an app in the background, or the battery is empty. */
    @Test
    fun anInterruptedExportIsDeletedAtTheNextStart() {
        val left = MemoryTarget()
        unfinished.writeText(left.address)
        val runner = newRunner(left)

        runner.clearInterrupted()

        val expected = ExportState.Stopped(StopReason.INTERRUPTED, "export.zip", isFileLeft = false)
        assertEquals(expected, runner.state.value)
        assertTrue(left.isDeleted)
        assertFalse(unfinished.exists())

        // Only once.
        runner.dismiss()
        runner.clearInterrupted()
        assertEquals(ExportState.Idle, runner.state.value)
    }
}
