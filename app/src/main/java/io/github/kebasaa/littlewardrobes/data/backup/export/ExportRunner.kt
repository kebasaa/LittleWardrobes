package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import android.net.Uri
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import java.io.File
import java.io.IOException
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

/** What the screen shows about the export. */
sealed interface ExportState {
    data object Idle : ExportState

    data class Running(val progress: ExportProgress) : ExportState

    data class Done(val report: ExportReport) : ExportState

    /**
     * There is no export.
     *
     * @property fileName of the file that was begun, null if unknown.
     * @property isFileLeft the incomplete file could not be deleted, so the user has to.
     */
    data class Stopped(val reason: StopReason, val fileName: String?, val isFileLeft: Boolean) : ExportState
}

enum class StopReason {
    CANCELLED,

    /** The app was ended in the middle of it. */
    INTERRUPTED,

    // As ExportProblem.
    READING,
    WRITING,
    CHECKING,
}

/**
 * Runs one export at a time, independently of the screen that started it. An export that does not succeed
 * leaves no file behind, or says that it does. One per app (AppContainer.exports).
 *
 * The functions are called on the main thread and return at once.
 *
 * @param unfinished remembers where an export is being written, in case the app is ended meanwhile. It stays until
 * the incomplete file is deleted or the user has read that it is left.
 * @param targetAt the target with an [ExportTarget.address] from an earlier start of the app.
 */
class ExportRunner(
    private val exporter: Exporter,
    private val unfinished: File,
    private val targetAt: (address: String) -> ExportTarget,
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    /** Cancelled to stop the export. The coroutine around it goes on and clears up. */
    private var stop: Job? = null

    /** Of an earlier start of the app. Shown after the result of the export that was started meanwhile. */
    @Volatile
    private var interrupted: ExportState.Stopped? = null

    private val oneAtATime = Mutex()

    /** Does nothing while another one is running. */
    fun start(scope: ExportScope, target: ExportTarget) {
        val previous = _state.value
        if (previous is ExportState.Running) return
        _state.value = ExportState.Running(ExportProgress(ExportProgress.Step.READING))
        val stop = Job().also { this.stop = it }
        coroutineScope.launch {
            oneAtATime.withLock {
                // Unless the user has just read about it.
                if (previous !is ExportState.Stopped) clearUp(next = target)
                _state.value = run(scope, target, stop)
            }
        }
    }

    fun cancel() {
        stop?.cancel()
    }

    /** The user has read the result. */
    fun dismiss() {
        val current = _state.value
        if (current is ExportState.Running) return
        val next = interrupted ?: ExportState.Idle
        if (!_state.compareAndSet(current, next)) return
        interrupted = null
        coroutineScope.launch {
            oneAtATime.withLock { if (_state.value == ExportState.Idle) unfinished.delete() }
        }
    }

    /** Clears up after an export during which the app was ended, if there was one. */
    fun clearInterrupted() {
        coroutineScope.launch {
            // After a result that is still shown, the note is about that one.
            oneAtATime.withLock { if (_state.value !is ExportState.Stopped) clearUp() }
        }
    }

    /** @param next what is written now. If it is the same file, it is needed and will be whole. */
    private fun clearUp(next: ExportTarget? = null) {
        val note = try {
            unfinished.readText()
        } catch (_: IOException) {
            return // There was none.
        }
        val address = note.substringBefore('\n')
        if (address == next?.address) return
        val name = note.substringAfter('\n', missingDelimiterValue = "").ifEmpty { null }
        val result = stopped(StopReason.INTERRUPTED, targetAt(address), name)
        // The user may have started another one in the meantime.
        if (!_state.compareAndSet(ExportState.Idle, result) && result.isFileLeft) interrupted = result
    }

    private suspend fun run(scope: ExportScope, target: ExportTarget, stop: Job): ExportState {
        target.keepAccess()
        val name = target.fileName()
        val reason = try {
            unfinished.writeText(target.address + "\n" + name.orEmpty())
            val report = withContext(stop) {
                exporter.export(scope, target) { _state.value = ExportState.Running(it) }
            }
            unfinished.delete()
            target.releaseAccess()
            return ExportState.Done(report)
        } catch (_: CancellationException) {
            StopReason.CANCELLED
        } catch (e: ExportException) {
            when (e.problem) {
                ExportProblem.READING -> StopReason.READING
                ExportProblem.WRITING -> StopReason.WRITING
                ExportProblem.CHECKING -> StopReason.CHECKING
            }
        } catch (_: Exception) {
            // Whatever it is, the app goes on and the user is told that there is no export.
            StopReason.READING
        }
        return stopped(reason, target, name)
    }

    /** @param knownName what the file was called when it was begun. */
    private fun stopped(reason: StopReason, target: ExportTarget, knownName: String?): ExportState.Stopped {
        val name = target.fileName() ?: knownName
        val isFileLeft = !target.delete()
        // Otherwise the note stays until the user has read the result, see dismiss.
        if (!isFileLeft) unfinished.delete()
        target.releaseAccess()
        return ExportState.Stopped(reason, name, isFileLeft)
    }

    companion object {
        fun create(context: Context, container: AppContainer): ExportRunner = ExportRunner(
            exporter = Exporter(
                context = context,
                database = container.database,
                media = MediaFiles(File(context.filesDir, "media")),
                sizeSlots = { container.sizeSlots.await() },
                shoeSizes = { container.shoeSizes.await() },
                settings = {
                    val sizeReminders = container.sizeReminders.settings.first()
                    ExportedSettings(
                        sizeReminderChildIds = sizeReminders.childIds,
                        sizeReminderWeeks = sizeReminders.warningWeeks,
                        birthRemindersOff = container.birthReminderStore.answers.first().switchedOff,
                    )
                },
            ),
            unfinished = File(context.noBackupFilesDir, "unfinished_export"),
            targetAt = { DocumentTarget(context, Uri.parse(it)) },
        )
    }
}
