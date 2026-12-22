package io.github.kebasaa.littlewardrobes.data.sync.protocol

import androidx.annotation.VisibleForTesting
import io.github.kebasaa.littlewardrobes.data.sync.discovery.PeerAddress
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.transport.FrameConnection
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerRefusedException
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerTrust
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import java.io.Closeable
import java.io.IOException
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Why the last sync with a phone did not happen or did not finish. */
enum class SyncProblem {
    /** Not found on this Wi-Fi, or it did not answer. Normal while it is away (SYNC-03). */
    NOT_FOUND,

    /** The connection broke off; the next sync goes on from where it stopped. */
    BROKEN_OFF,

    /** One of the two phones has another version of the app. */
    OTHER_VERSION,

    /** The phone is in another household. */
    OTHER_HOUSEHOLD,

    /** The other phone does not sync with this one: it removed it from the household, or does not know it yet. */
    NOT_PAIRED,

    /**
     * A sync between the two phones is running already, or the other phone has not noticed yet that the last one
     * broke off. Nothing was exchanged; trying again shortly works.
     */
    BUSY,

    /** Stopped by [HouseholdSync.stop]; the next sync goes on from there. */
    STOPPED,
}

/**
 * What the sync is doing now (SYNC-13); when each phone last synced is in `SyncPeer.lastSyncAt`.
 *
 * @property running the device IDs of the phones it is syncing with right now.
 * @property problems of the last attempt with each phone, until a sync with it works.
 * @property progress how far each running sync is.
 */
data class SyncActivity(
    val running: Set<String> = emptySet(),
    val problems: Map<String, SyncProblem> = emptyMap(),
    val progress: Map<String, SyncProgress> = emptyMap(),
)

/** What "Sync now" did. */
data class SyncRound(
    /** The phones it synced with. */
    val synced: List<String>,
    /** The phones it could not sync with, and why. */
    val failed: Map<String, SyncProblem>,
)

/**
 * "Sync now", started with [HouseholdSync.start].
 *
 * @property last what the last one did, until [HouseholdSync.forgetLast]; null also if it was stopped ([wasStopped]).
 */
data class ManualSync(
    val isRunning: Boolean = false,
    val last: SyncRound? = null,
    val wasStopped: Boolean = false,
)

/**
 * The household sync of this phone (work_plan.md B8 "Protocol", "Triggers and status"; SYNC-09, SYNC-13): the
 * listener that other phones connect to, and "Sync now" with the phones found on the Wi-Fi.
 *
 * - A sync starts only by hand ([start]), with the daily sync if the parents turned it on (`SyncWorker`), and
 *   right after a pairing with the new phone. Never just because a phone is found (user decision, 2026-12-21).
 * - The phone that is called has to answer, so the TLS listener runs while someone needs it ([whileListening]):
 *   the app while it is on screen and a phone is paired ([whileOpen]), "Sync now" and the daily sync while they run.
 *   It listens on [port] if it is free, else on any port, and is advertised with DNS-SD. With a fixed port, the
 *   address where a phone was last seen still works when discovery finds nothing.
 * - It accepts only the paired phones that are not removed, pinned by their certificates.
 * - One sync with a phone at a time. If two phones call each other at the same moment, the one with the smaller
 *   device ID keeps its call and the other answers it.
 * - Each running sync says how far it is ([SyncActivity.progress]) and can be stopped ([stop]); the next one goes
 *   on where it stopped. A sync runs in a job of its own, so stopping it leaves the listener and the caller going.
 * - A sync that another phone has started goes on when the listener stops (the app leaves the screen, the daily
 *   sync ends), until it ends or its connection times out.
 * - Nothing that goes wrong in a sync ends the app: it becomes a [SyncProblem].
 *
 * @param scope lives as long as the app.
 * @param afterSync runs after each sync that brought something.
 */
class HouseholdSync(
    private val data: SyncData,
    private val transport: TlsTransport,
    private val network: PeerNetwork,
    private val peers: PeerRepository,
    private val scope: CoroutineScope,
    private val afterSync: suspend () -> Unit = {},
    private val port: Int = PORT,
    private val batchSize: Int = SyncSession.DEFAULT_BATCH,
    private val findMillis: Long = FIND_MILLIS,
) {
    private val activity = MutableStateFlow(SyncActivity())
    private val listeners = MutableStateFlow(0)
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val jobs = ConcurrentHashMap<String, Job>()

    /** How often [stop] was called: a round of [syncNow] started before the last one goes no further. */
    private val stops = AtomicInteger()

    /** What it is doing now. */
    val state: StateFlow<SyncActivity> = activity.asStateFlow()

    private val manualSync = MutableStateFlow(ManualSync())
    private var manualJob: Job? = null

    /** "Sync now": whether it runs, and what it did. */
    val manual: StateFlow<ManualSync> = manualSync.asStateFlow()

    /** The port of the listener while it runs, else null. */
    private val listening = MutableStateFlow<Int?>(null)

    /** For tests and the status: where this phone listens now. */
    val listeningPort: StateFlow<Int?> = listening.asStateFlow()

    init {
        scope.launch {
            listeners.map { it > 0 }.distinctUntilChanged().collectLatest { needed ->
                if (needed) listenUntilCancelled()
            }
        }
        scope.launch {
            peers.newlyPaired.collect { id -> scope.launch { syncNow(only = id) } }
        }
    }

    /** Runs [block] with the listener running. */
    suspend fun <T> whileListening(block: suspend () -> T): T {
        listeners.update { it + 1 }
        try {
            return block()
        } finally {
            listeners.update { it - 1 }
        }
    }

    /**
     * While the app is on screen, until cancelled: listening, so that the other phones of the household can sync
     * with this one. The only sync it starts is the first one with a phone that has just been paired
     * ([PeerRepository.pairedHere]), in case [PeerRepository.newlyPaired] came before this object existed. Nothing
     * runs while no other phone is paired.
     */
    suspend fun whileOpen(): Nothing {
        peers.trusted.map { list -> list.map { it.id }.toSet() }.distinctUntilChanged().collectLatest { ids ->
            if (ids.isEmpty()) return@collectLatest
            whileListening {
                for (id in ids) {
                    if (peers.pairedHere(id) && !data.hasSynced(id)) syncNow(only = id)
                }
                awaitCancellation()
            }
        }
        awaitCancellation()
    }

    /**
     * "Sync now" of the Household screen: [syncNow], which goes on when the screen is left. Does nothing while it
     * runs already. How it stands is in [manual].
     */
    fun start() {
        if (manualSync.getAndUpdate { if (it.isRunning) it else ManualSync(isRunning = true) }.isRunning) return
        var round: SyncRound? = null
        val job = scope.launch { round = syncNow() }
        manualJob = job
        // Also if it is stopped before it has begun.
        job.invokeOnCompletion { manualSync.value = ManualSync(last = round, wasStopped = round == null) }
    }

    /** What the last "Sync now" did has been read. */
    fun forgetLast() {
        manualSync.update { if (it.isRunning) it else ManualSync() }
    }

    /**
     * Stops the syncs that are running, both ways, "Sync now" and the other rounds of [syncNow]. The next sync with
     * each phone goes on where it stopped. The listener goes on.
     */
    fun stop() {
        stops.incrementAndGet()
        manualJob?.cancel()
        jobs.values.forEach { it.cancel() }
    }

    /**
     * Syncs with every phone of the household that can be found ([only] that one, if given), one after the other.
     * Listens meanwhile, so that they can call too.
     */
    suspend fun syncNow(only: String? = null): SyncRound = whileListening {
        val round = stops.get()
        val devices = orOnFailure({ emptyList() }) { peers.trusted.first() }.filter { only == null || it.id == only }
        if (devices.isEmpty()) return@whileListening SyncRound(emptyList(), emptyMap())
        val addresses = orOnFailure({ emptyMap() }) { network.find(devices.map { it.id }.toSet(), findMillis) }
        val outcomes = devices.associate { device ->
            val problem = if (stops.get() != round) {
                SyncProblem.STOPPED
            } else {
                syncWith(device, addresses[device.id].orEmpty())
            }
            device.id to problem
        }
        SyncRound(
            synced = outcomes.filterValues { it == null }.keys.toList(),
            failed = outcomes.filterValues { it != null }.mapValues { checkNotNull(it.value) },
        )
    }

    /**
     * Calls [device] at the first of [addresses] that answers and syncs with it. Returns null if it worked, else the
     * problem; [SyncProblem.BUSY] if a sync with it is running already, here or on the other phone.
     */
    suspend fun syncWith(device: PairedDevice, addresses: List<PeerAddress>): SyncProblem? {
        val lock = lockOf(device.id)
        if (!lock.tryLock()) return noted(device.id, SyncProblem.BUSY)
        try {
            return orOnFailure({ noted(device.id, SyncProblem.BROKEN_OFF) }) {
                if (!data.isPaired(device.id)) return@orOnFailure SyncProblem.NOT_PAIRED
                var isRefused = false
                val connection = connectToAny(addresses, PeerTrust.only(device.fingerprint)) { isRefused = true }
                    ?: return@orOnFailure noted(
                        device.id,
                        if (isRefused) SyncProblem.NOT_PAIRED else SyncProblem.NOT_FOUND,
                    )
                running(device.id, connection) {
                    val session = SyncSession(connection, data, batchSize, onProgress = progressOf(device.id))
                    if (!session.call()) return@running SyncProblem.BUSY
                    if (session.received > 0) afterSync()
                    null
                }
            }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun listenUntilCancelled() {
        while (true) {
            // E.g. the key cannot be read just now: again later.
            orOnFailure({}) { listen() }
            delay(RETRY_MILLIS)
        }
    }

    /** Until cancelled or the listener fails. */
    private suspend fun listen() = withContext(Dispatchers.IO) {
        val trusted = MutableStateFlow(peers.trusted.first().map { it.fingerprint }.toSet())
        val trust = PeerTrust { it in trusted.value }
        val listener = try {
            transport.listen(trust, port)
        } catch (e: SocketException) {
            transport.listen(trust, 0) // The port is taken.
        }
        listening.value = listener.port
        try {
            coroutineScope {
                launch { peers.trusted.collect { list -> trusted.value = list.map { it.fingerprint }.toSet() } }
                launch { network.advertise(listener.port) }
                // Undispatched, so that it closes the listener also if this is cancelled at once.
                launch(start = CoroutineStart.UNDISPATCHED) { closeOnCancel(listener) }
                while (isActive) {
                    val connection = try {
                        listener.accept()
                    } catch (e: IOException) {
                        if (isActive) throw e
                        break
                    }
                    // Not a child: a sync that has started ends by itself, also once the listener stops.
                    scope.launch { answer(connection) }
                }
                // Cancelled: the advertising ends with it.
            }
        } finally {
            listening.value = null
            listener.close()
        }
    }

    private suspend fun answer(connection: FrameConnection) {
        val peer = connection.peerFingerprint
        orOnFailure<Unit>({
            connection.close()
            noted(peer, SyncProblem.BROKEN_OFF)
        }) {
            answer(connection, peer)
        }
    }

    private suspend fun answer(connection: FrameConnection, peer: String) {
        val session = SyncSession(connection, data, batchSize, onProgress = progressOf(peer))
        val refusal = connection.closingOnCancel(thenClose = false) {
            try {
                session.awaitHello()
                null
            } catch (e: SyncRefusedException) {
                e.reason.problem
            }
        }
        if (refusal != null) {
            connection.close()
            noted(peer, refusal)
            return
        }
        val lock = lockOf(peer)
        val isOurs = lock.tryLock() ||
            (data.deviceId() > peer && withTimeoutOrNull(BUSY_WAIT_MILLIS) { lock.lock() } != null)
        if (!isOurs) {
            connection.closingOnCancel { session.busy() }
            return
        }
        try {
            running(peer, connection) {
                session.answer()
                if (session.received > 0) afterSync()
                null
            }
        } finally {
            lock.unlock()
        }
    }

    /** The lock that lets one sync with [peer] run at a time. */
    @VisibleForTesting
    internal fun lockOf(peer: String): Mutex = locks.getOrPut(peer) { Mutex() }

    /**
     * Runs [block] on [connection] as the sync with [peer], in a job of its own that [stop] cancels, and closes the
     * connection at its end. Returns the problem, if any: [SyncProblem.STOPPED] if it was stopped. Only a cancelled
     * caller ends with a [CancellationException].
     */
    private suspend fun running(
        peer: String,
        connection: FrameConnection,
        block: suspend () -> SyncProblem?,
    ): SyncProblem? {
        var problem: SyncProblem? = null
        try {
            coroutineScope {
                val job = launch(start = CoroutineStart.LAZY) {
                    problem = orOnFailure({ problemOf(it) }) { connection.closingOnCancel { block() } }
                }
                jobs[peer] = job
                // Only now, so that a stop finds the job of every sync that is shown as running.
                activity.update { it.copy(running = it.running + peer) }
                try {
                    job.join()
                } finally {
                    jobs.remove(peer, job)
                }
                // Stopped: the closed connection may have ended it with an IOException first.
                if (job.isCancelled) problem = SyncProblem.STOPPED
            }
        } finally {
            connection.close()
            activity.update { it.copy(running = it.running - peer, progress = it.progress - peer) }
        }
        return noted(peer, problem)
    }

    private fun progressOf(peer: String): (SyncProgress) -> Unit = { progress ->
        activity.update { it.copy(progress = it.progress + (peer to progress)) }
    }

    private fun noted(peer: String, problem: SyncProblem?): SyncProblem? {
        activity.update { state ->
            state.copy(problems = if (problem == null) state.problems - peer else state.problems + (peer to problem))
        }
        return problem
    }

    /**
     * The first connection that works, or null. A phone at an old address with another certificate is refused, and
     * so is an address that is no address (e.g. a port out of range). [onRefused]: the phone was there but did not
     * accept this one.
     */
    private suspend fun connectToAny(
        addresses: List<PeerAddress>,
        trust: PeerTrust,
        onRefused: () -> Unit,
    ): FrameConnection? = withContext(Dispatchers.IO) {
        for (address in addresses) {
            val connection = orOnFailure({ e ->
                if (e is PeerRefusedException) onRefused()
                null
            }) { transport.connect(address.address, address.port, trust) }
            if (connection != null) return@withContext connection
        }
        null
    }

    companion object {
        /** The port it listens on if it is free. Not one that the platform gives out for a port of 0. */
        const val PORT = 47_632

        /** How long "Sync now" looks for the phones on the Wi-Fi. */
        const val FIND_MILLIS = 8_000L

        private const val RETRY_MILLIS = 30_000L

        /** How long a call waits for a sync with the same phone in the other direction to end. */
        private const val BUSY_WAIT_MILLIS = 20_000L

        /** What a sync that threw [e] is. */
        private fun problemOf(e: Exception): SyncProblem =
            (e as? SyncRefusedException)?.reason?.problem ?: SyncProblem.BROKEN_OFF

        private val Refusal.problem: SyncProblem
            get() = when (this) {
                Refusal.VERSION -> SyncProblem.OTHER_VERSION
                Refusal.HOUSEHOLD -> SyncProblem.OTHER_HOUSEHOLD
                Refusal.NOT_PAIRED -> SyncProblem.NOT_PAIRED
            }

        /**
         * [block], or [onFailure] of what it threw: a sync that fails in any way must not end the app. A database
         * that cannot take the rows of the other phone is a sync that broke off, and is tried again later.
         */
        private inline fun <T> orOnFailure(onFailure: (Exception) -> T, block: () -> T): T = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
        }

        /** Waits until cancelled, then closes [closeable]: a blocking call on it ends then. */
        private suspend fun closeOnCancel(closeable: Closeable): Nothing {
            try {
                awaitCancellation()
            } finally {
                closeable.close()
            }
        }

        /**
         * Runs [block] (on `Dispatchers.IO`) and closes the connection if it is cancelled or fails, at once, which ends
         * a blocking read; and at its end if [thenClose]. The closer is a child of the same scope as [block], so
         * cancelling the caller cancels both, and it starts at once, so that it closes also if that happens early.
         */
        private suspend fun <T> FrameConnection.closingOnCancel(
            thenClose: Boolean = true,
            block: suspend () -> T,
        ): T = coroutineScope {
            val connection = this@closingOnCancel
            val isFinished = AtomicBoolean(false)
            val closer = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    if (!isFinished.get()) connection.close()
                }
            }
            try {
                withContext(Dispatchers.IO) { block() }.also { isFinished.set(true) }
            } finally {
                closer.cancel()
                if (thenClose) connection.close()
            }
        }
    }
}
