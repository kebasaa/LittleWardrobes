package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.sync.discovery.PeerAddress
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.transport.FrameConnection
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerTrust
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import java.io.Closeable
import java.io.IOException
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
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

    /** The other phone does not sync with this one: it removed it from the household. */
    NOT_PAIRED,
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
) {
    /** No phone was paired. */
    val hadNoPeers: Boolean get() = synced.isEmpty() && failed.isEmpty()
}

/**
 * The household sync of this phone (work_plan.md B8 "Protocol", "Triggers and status"; SYNC-09, SYNC-13): the
 * listener that other phones connect to, and "Sync now" with the phones found on the Wi-Fi.
 *
 * - A sync starts only by hand ([syncNow]), with the daily sync if the parents turned it on (`SyncWorker`), and
 *   right after a pairing with the new phone. Never just because a phone is found (user decision, 2026-12-21).
 * - The phone that is called has to answer, so the TLS listener runs while someone needs it ([whileListening]):
 *   the app while it is on screen and a phone is paired ([whileOpen]), "Sync now" and the daily sync while they run.
 *   It listens on [port] if it is free, else on any port, and is advertised with DNS-SD. With a fixed port, the
 *   address where a phone was last seen still works when discovery finds nothing.
 * - It accepts only the paired phones that are not removed, pinned by their certificates.
 * - One sync with a phone at a time. If two phones call each other at the same moment, the one with the smaller
 *   device ID keeps its call and the other answers it.
 * - Each running sync says how far it is ([SyncActivity.progress]) and can be stopped ([stop]); the next one goes
 *   on where it stopped.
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

    /** What it is doing now. */
    val state: StateFlow<SyncActivity> = activity.asStateFlow()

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
     * with this one. The only sync it starts is the first one with a phone that has just been paired, in case
     * [PeerRepository.newlyPaired] came before this object existed. Nothing runs while no other phone is paired.
     */
    suspend fun whileOpen(): Nothing {
        peers.trusted.map { list -> list.map { it.id }.toSet() }.distinctUntilChanged().collectLatest { ids ->
            if (ids.isEmpty()) return@collectLatest
            whileListening {
                for (id in ids) {
                    if (!data.hasSynced(id)) syncNow(only = id)
                }
                awaitCancellation()
            }
        }
        awaitCancellation()
    }

    /** Stops the syncs that are running, both ways. The next sync with each phone goes on where it stopped. */
    fun stop() {
        jobs.values.forEach { it.cancel() }
    }

    /**
     * Syncs with every phone of the household that can be found ([only] that one, if given), one after the other.
     * Listens meanwhile, so that they can call too.
     */
    suspend fun syncNow(only: String? = null): SyncRound = whileListening {
        val devices = peers.trusted.first().filter { only == null || it.id == only }
        if (devices.isEmpty()) return@whileListening SyncRound(emptyList(), emptyMap())
        val addresses = orOnFailure({ emptyMap() }) { network.find(devices.map { it.id }.toSet(), findMillis) }
        val outcomes = devices.associate { it.id to syncWith(it, addresses[it.id].orEmpty()) }
        SyncRound(
            synced = outcomes.filterValues { it == null }.keys.toList(),
            failed = outcomes.filterValues { it != null }.mapValues { checkNotNull(it.value) },
        )
    }

    /**
     * Calls [device] at the first of [addresses] that answers and syncs with it. Returns null if it worked or a sync
     * with it is running already, else the problem.
     */
    suspend fun syncWith(device: PairedDevice, addresses: List<PeerAddress>): SyncProblem? {
        val lock = lockOf(device.id)
        if (!lock.tryLock()) return null
        try {
            if (!data.isPaired(device.id)) return SyncProblem.NOT_PAIRED
            val connection = connectToAny(addresses, PeerTrust.only(device.fingerprint))
                ?: return noted(device.id, SyncProblem.NOT_FOUND)
            return running(device.id) {
                connection.closingOnCancel {
                    val session = SyncSession(connection, data, batchSize, onProgress = progressOf(device.id))
                    val isDone = session.call()
                    if (isDone && session.received > 0) afterSync()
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
                launch { closeOnCancel(listener) }
                while (isActive) {
                    val connection = try {
                        listener.accept()
                    } catch (e: IOException) {
                        if (isActive) throw e
                        break
                    }
                    launch { answer(connection) }
                }
                // Cancelled: the children end with it.
            }
        } finally {
            listening.value = null
            listener.close()
        }
    }

    private suspend fun answer(connection: FrameConnection) {
        val peer = connection.peerFingerprint
        orOnFailure({ noted(peer, SyncProblem.BROKEN_OFF) }) { answer(connection, peer) }
    }

    private suspend fun answer(connection: FrameConnection, peer: String) {
        connection.closingOnCancel<Unit> {
            val session = SyncSession(connection, data, batchSize, onProgress = progressOf(peer))
            try {
                session.awaitHello()
            } catch (e: SyncRefusedException) {
                noted(peer, e.reason.problem)
                return@closingOnCancel
            }
            val lock = lockOf(peer)
            val isOurs = lock.tryLock() ||
                (data.deviceId() > peer && withTimeoutOrNull(BUSY_WAIT_MILLIS) { lock.lock() } != null)
            if (!isOurs) {
                session.busy()
                return@closingOnCancel
            }
            try {
                running(peer) {
                    session.answer()
                    if (session.received > 0) afterSync()
                }
            } finally {
                lock.unlock()
            }
        }
    }

    private fun lockOf(peer: String): Mutex = locks.getOrPut(peer) { Mutex() }

    /** Runs [block] as the sync with [peer] and returns its problem, if any. [stop] cancels it. */
    private suspend fun running(peer: String, block: suspend () -> Unit): SyncProblem? {
        val job = currentCoroutineContext().job
        jobs[peer] = job
        activity.update { it.copy(running = it.running + peer) }
        val problem = try {
            orOnFailure<SyncProblem?>({ (it as? SyncRefusedException)?.reason?.problem ?: SyncProblem.BROKEN_OFF }) {
                block()
                null
            }
        } finally {
            jobs.remove(peer, job)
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

    /** The first connection that works, or null. A phone at an old address with another certificate is refused. */
    private suspend fun connectToAny(addresses: List<PeerAddress>, trust: PeerTrust): FrameConnection? =
        withContext(Dispatchers.IO) {
            for (address in addresses) {
                try {
                    return@withContext transport.connect(address.address, address.port, trust)
                } catch (e: IOException) {
                    // The next one.
                }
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

        /** Runs [block] (on `Dispatchers.IO`) and closes the connection at its end, or as soon as it is cancelled. */
        private suspend fun <T> FrameConnection.closingOnCancel(block: suspend () -> T): T = coroutineScope {
            val connection = this@closingOnCancel
            val closer = launch { closeOnCancel(connection) }
            try {
                withContext(Dispatchers.IO) { block() }
            } finally {
                closer.cancel()
                connection.close()
            }
        }
    }
}
