package io.github.kebasaa.littlewardrobes.data.backup.restore

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the screen is told, from choosing a file to the result. */
@RunWith(RobolectricTestRunner::class)
class ImportRunnerTest {
    @get:Rule
    val phones = SyncPhones()

    private val phone by lazy { phones.add("phone") }
    private val target by lazy { ImportPhone(phone) }
    private var importedTimes = 0
    private val runner by lazy { ImportRunner(target.importer, onImported = { importedTimes++ }) }

    private lateinit var export: ByteArray

    @Before
    fun prepare() {
        runBlocking {
            val old = phones.add("old")
            old.addChild("anna", "Anna", photoAssetId = old.addPhoto("Anna").id)
            export = old.export()
        }
    }

    /** The next state that is not only progress. */
    private suspend fun ReceiveTurbine<ImportState>.afterRunning(): ImportState {
        while (true) {
            val state = awaitItem()
            if (state !is ImportState.Running) return state
        }
    }

    private fun watching(validate: suspend ReceiveTurbine<ImportState>.() -> Unit) = runTest {
        runner.state.test(timeout = 20.seconds) {
            assertEquals(ImportState.Idle, awaitItem())
            validate()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aFileIsImportedAfterTheUserHasAgreed() = watching {
        runner.open(MemorySource(export))
        val ready = afterRunning() as ImportState.Ready
        assertEquals(1, ready.summary.counts.added)
        assertNull(phone.child("anna"))

        runner.start(bringBackDeleted = false)
        val done = afterRunning() as ImportState.Done
        assertEquals(ready.summary.counts, done.report.counts)
        assertEquals("Anna", phone.child("anna")?.name)

        runner.dismiss()
        assertEquals(ImportState.Idle, afterRunning())
        // The file is not kept for a second time.
        runner.start(bringBackDeleted = false)
        assertEquals(ImportState.Idle, runner.state.value)
        assertEquals(1, importedTimes)
    }

    @Test
    fun theUserCanDecideAgainstIt() = watching {
        runner.open(MemorySource(export))
        assertTrue(afterRunning() is ImportState.Ready)
        runner.dismiss()
        assertEquals(ImportState.Idle, afterRunning())
        runner.start(bringBackDeleted = false)
        assertEquals(ImportState.Idle, runner.state.value)
        assertNull(phone.child("anna"))
    }

    @Test
    fun aFileThatIsRefusedSaysWhy() = watching {
        runner.open(MemorySource(ByteArray(100)))
        assertEquals(ImportState.Stopped(ImportProblem.NOT_AN_EXPORT), afterRunning())
    }

    @Test
    fun cancellingIsNoProblem() = watching {
        runner.open(MemorySource(export) { runner.cancel() })
        assertEquals(ImportState.Stopped(problem = null), afterRunning())
        assertEquals(emptyList<File>(), target.leftovers())
    }

    /** Cancelled so late that everything is saved: then the result is shown, and not "nothing was changed". */
    @Test
    fun whatWasImportedIsNotCalledCancelled() = watching {
        target.onSettings = { runner.cancel() }
        runner.open(MemorySource(export))
        assertTrue(afterRunning() is ImportState.Ready)
        runner.start(bringBackDeleted = false)
        assertTrue(afterRunning() is ImportState.Done)
        assertEquals("Anna", phone.child("anna")?.name)
    }
}
