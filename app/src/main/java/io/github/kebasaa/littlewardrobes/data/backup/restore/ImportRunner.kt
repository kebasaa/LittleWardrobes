package io.github.kebasaa.littlewardrobes.data.backup.restore

import android.content.Context
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderStore
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the screen shows about the import. */
sealed interface ImportState {
    data object Idle : ImportState

    data class Running(val progress: ImportProgress) : ImportState

    /** The file was checked. Waits for [ImportRunner.start] or [ImportRunner.dismiss]. */
    data class Ready(val summary: ImportSummary) : ImportState

    data class Done(val report: ImportReport) : ImportState

    /**
     * Nothing was changed.
     *
     * @property problem null if the user has cancelled.
     */
    data class Stopped(val problem: ImportProblem?) : ImportState
}

/**
 * Runs one import at a time, independently of the screen that started it. One per app (AppContainer.imports).
 *
 * The functions are called on the main thread and return at once, except [clearUp].
 *
 * @param onImported what else has to know of new records, after each import.
 */
class ImportRunner(
    private val importer: Importer,
    private val onImported: () -> Unit = {},
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    /** The file of [ImportState.Ready]. */
    @Volatile
    private var prepared: PreparedImport? = null

    /** Cancelled to stop what is running. The coroutine around it goes on and clears up. */
    private var stop: Job? = null

    private val oneAtATime = Mutex()

    /** Checks a file that the user has chosen. Does nothing while something is running. */
    fun open(source: ImportSource) {
        if (_state.value is ImportState.Running) return
        prepared = null
        runWork(ImportProgress(ImportProgress.Step.CHECKING)) { result ->
            val file = importer.check(source, ::show)
            prepared = file
            result(ImportState.Ready(file.summary))
        }
    }

    /**
     * Imports the file that was checked.
     *
     * @param bringBackDeleted whether what was deleted for good on this phone comes back.
     */
    fun start(bringBackDeleted: Boolean) {
        val file = prepared ?: return
        if (_state.value !is ImportState.Ready) return
        prepared = null
        runWork(ImportProgress(ImportProgress.Step.COPYING)) { result ->
            importer.run(file, bringBackDeleted, ::show) { report ->
                result(ImportState.Done(report))
                onImported()
            }
        }
    }

    fun cancel() {
        stop?.cancel()
    }

    /** The user has read the result, or does not want to import the file. */
    fun dismiss() {
        if (_state.value is ImportState.Running) return
        prepared = null
        _state.value = ImportState.Idle
    }

    /** As [clearUp], without waiting for it. */
    fun clearInterrupted() {
        coroutineScope.launch { clearUp() }
    }

    /** Clears up after an import during which the app was ended, if there was one. */
    suspend fun clearUp() {
        oneAtATime.withLock {
            try {
                importer.clearUp()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // What is left stays noted until the next time.
            }
        }
    }

    private fun show(progress: ImportProgress) {
        _state.value = ImportState.Running(progress)
    }

    /**
     * @param work hands its result to the function that it gets. Returning it would not do: if the user cancels at the
     *   very moment when everything has been saved, the returned value is lost, and the screen would say that nothing
     *   was changed.
     */
    private fun runWork(first: ImportProgress, work: suspend (result: (ImportState) -> Unit) -> Unit) {
        show(first)
        val stop = Job().also { this.stop = it }
        coroutineScope.launch {
            oneAtATime.withLock {
                var result: ImportState? = null
                val problem = try {
                    withContext(stop) { work { result = it } }
                    null
                } catch (_: CancellationException) {
                    null
                } catch (e: ImportException) {
                    e.problem
                } catch (_: Exception) {
                    // Whatever it is, the app goes on and the user is told that nothing was changed.
                    ImportProblem.FAILED
                }
                _state.value = result ?: ImportState.Stopped(problem)
            }
        }
    }

    companion object {
        fun create(context: Context, container: AppContainer): ImportRunner = ImportRunner(
            importer = Importer(
                context = context,
                database = container.database,
                tables = container.tables,
                merge = container.merge,
                clock = container.localDevice.clock,
                media = MediaFiles(File(context.filesDir, "media")),
                placing = File(context.noBackupFilesDir, "unfinished_import"),
                applySettings = { settings, isNewPhone ->
                    val reminders = container.sizeReminders
                    if (isNewPhone) {
                        val weeks = settings.sizeReminderWeeks
                            .coerceIn(SizeReminderStore.MIN_WARNING_WEEKS, SizeReminderStore.MAX_WARNING_WEEKS)
                        reminders.changeWarningWeeks(by = weeks - reminders.settings.first().warningWeeks)
                    }
                    settings.sizeReminderChildIds.forEach { reminders.setOn(it, true) }
                    settings.birthRemindersOff.forEach { container.birthReminderStore.switchOff(it) }
                },
                // The photos are the large part, and the database is in the same storage.
                freeBytes = { context.filesDir.usableSpace },
            ),
            // The size reminders look after themselves, see SizeReminderWorker.
            onImported = { PhotoReminderWorker.schedule(context) },
        )
    }
}
