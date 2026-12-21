package io.github.kebasaa.littlewardrobes.ui.sync.status

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.AppContainer
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncActivity
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncProblem
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncProgress
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncRound
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How the sync with one phone of the household stands; [progress] while it runs. */
data class PeerStatus(
    val device: PairedDevice,
    val lastSyncAt: Instant?,
    val isRunning: Boolean,
    val problem: SyncProblem?,
    val progress: SyncProgress? = null,
)

/** What "Sync now" did, for the message under it. */
enum class SyncNowResult { DONE, NOT_FOUND, FAILED, STOPPED, BUSY }

/**
 * The sync part of the Household screen (SYNC-13).
 *
 * @property toReview conflicts and deletions to look at.
 * @property isSyncing "Sync now" is running.
 * @property isDaily "Sync once a day" is on.
 */
data class SyncStatusUi(
    val peers: List<PeerStatus>,
    val toReview: Int,
    val isSyncing: Boolean,
    val result: SyncNowResult?,
    val isDaily: Boolean = false,
) {
    /** A sync is running, started here or by another phone: it can be stopped. */
    val canStop: Boolean get() = isSyncing || peers.any { it.isRunning }
}

/** What the top bar shows. */
sealed interface SyncIndicatorState {
    data object Idle : SyncIndicatorState
    /** [fraction] of the sync done, where it is known. */
    data class Running(val fraction: Float? = null) : SyncIndicatorState

    /** Something to review, or a problem that does not go away by itself. */
    data class Attention(val toReview: Int) : SyncIndicatorState
}

/** The problems that need the parents: the others pass by themselves, with the next sync. */
private val lastingProblems = setOf(SyncProblem.OTHER_VERSION, SyncProblem.OTHER_HOUSEHOLD, SyncProblem.NOT_PAIRED)

/**
 * The flows the status comes from. The sync itself is only started once a phone is paired, so nothing listens on the
 * network before that, also not in the UI tests.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SyncStatusSource(private val container: AppContainer) {
    val trusted: Flow<List<PairedDevice>> = container.peers.trusted

    val activity: Flow<SyncActivity> = trusted.map { it.isNotEmpty() }.distinctUntilChanged()
        .flatMapLatest { isPaired -> if (isPaired) container.sync.state else flowOf(SyncActivity()) }

    /** None on a phone with viewing only, which decides nothing (SYNC-15). */
    val toReview: Flow<Int> = combine(
        container.syncConflicts.open,
        container.deletionQuestions.open,
        container.access.canChange,
    ) { conflicts, deletions, canChange -> if (canChange) conflicts.size + deletions.size else 0 }
        .distinctUntilChanged()

    val syncPeers: Flow<List<SyncPeerEntity>> = container.database.syncPeerDao().observeAll()

    val isDaily: Flow<Boolean> = container.syncSettings.isDaily
}

/** The status in the Household screen, and "Sync now". */
class SyncStatusViewModel internal constructor(
    private val source: SyncStatusSource,
    private val runSync: suspend () -> SyncRound,
    private val stopSyncs: () -> Unit,
    private val setDaily: suspend (Boolean) -> Unit,
) : ViewModel() {
    private val isSyncing = MutableStateFlow(false)
    private val result = MutableStateFlow<SyncNowResult?>(null)
    private var syncJob: Job? = null

    val ui: StateFlow<SyncStatusUi?> = combine(
        combine(source.trusted, source.syncPeers, source.activity) { d, r, a -> peerStatus(d, r, a) },
        source.toReview,
        isSyncing,
        result,
        source.isDaily,
    ) { peers, toReview, syncing, last, isDaily -> SyncStatusUi(peers, toReview, syncing, last, isDaily) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), initialValue = null)

    /** Syncs with every phone of the household that can be found. */
    fun syncNow() {
        if (isSyncing.value) return
        isSyncing.value = true
        result.value = null
        syncJob = viewModelScope.launch {
            try {
                val round = runSync()
                result.value = resultOf(round)
            } finally {
                isSyncing.value = false
            }
        }
    }

    /** Stops the syncs that are running; the next one goes on where they stopped. */
    fun stop() {
        val running = syncJob?.takeIf { it.isActive }
        if (running != null) {
            running.cancel()
            result.value = SyncNowResult.STOPPED
        }
        stopSyncs()
    }

    fun setDailySync(on: Boolean) {
        viewModelScope.launch { setDaily(on) }
    }

    private fun peerStatus(devices: List<PairedDevice>, rows: List<SyncPeerEntity>, activity: SyncActivity) =
        devices.map { device ->
            PeerStatus(
                device = device,
                lastSyncAt = rows.firstOrNull { it.deviceId == device.id }?.lastSyncAt,
                isRunning = device.id in activity.running,
                problem = activity.problems[device.id],
                progress = activity.progress[device.id],
            )
        }

    companion object {
        private const val STOP_MILLIS = 5_000L

        /** What a round of "Sync now" says: a phone that was busy is no sync that worked. */
        internal fun resultOf(round: SyncRound): SyncNowResult {
            val problems = round.failed.values
            return when {
                problems.isEmpty() -> SyncNowResult.DONE
                SyncProblem.STOPPED in problems -> SyncNowResult.STOPPED
                round.synced.isEmpty() && problems.all { it == SyncProblem.NOT_FOUND } -> SyncNowResult.NOT_FOUND
                problems.all { it == SyncProblem.BUSY || it == SyncProblem.NOT_FOUND } -> SyncNowResult.BUSY
                else -> SyncNowResult.FAILED
            }
        }

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                SyncStatusViewModel(
                    source = SyncStatusSource(container),
                    runSync = { container.sync.syncNow() },
                    stopSyncs = { container.sync.stop() },
                    setDaily = container.syncSettings::setDaily,
                )
            }
        }
    }
}

/** The sync icon in the top bar (SYNC-13). */
class SyncIndicatorViewModel internal constructor(source: SyncStatusSource) : ViewModel() {
    val state: StateFlow<SyncIndicatorState> = combine(source.trusted, source.activity, source.toReview) {
            devices, activity, toReview ->
        val ids = devices.map { it.id }.toSet()
        when {
            toReview > 0 || activity.problems.any { (id, problem) -> id in ids && problem in lastingProblems } ->
                SyncIndicatorState.Attention(toReview)
            activity.running.isNotEmpty() -> SyncIndicatorState.Running(
                activity.progress.values.firstNotNullOfOrNull { progress ->
                    progress.total?.let { total -> progress.done.toFloat() / total }
                },
            )
            else -> SyncIndicatorState.Idle
        }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), initialValue = SyncIndicatorState.Idle)

    companion object {
        private const val STOP_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SyncIndicatorViewModel(SyncStatusSource((this[APPLICATION_KEY] as LittleWardrobesApp).container))
            }
        }
    }
}
