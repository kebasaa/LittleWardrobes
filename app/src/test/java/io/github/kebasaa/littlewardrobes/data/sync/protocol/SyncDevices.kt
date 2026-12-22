package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.discovery.PeerAddress
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.rules.ExternalResource

/**
 * A phone with the whole household sync: its own key, database and peers ([PairingPhone]) and its [HouseholdSync],
 * listening on the loopback address on a port of its own.
 */
class SyncDevice(val pairing: PairingPhone, scope: CoroutineScope, network: PeerNetwork) {
    val id: String get() = pairing.id
    val phone: SyncPhone get() = pairing.phone

    val data = SyncData(
        database = phone.db,
        changes = phone.changes,
        merge = phone.merge,
        deletions = phone.questions,
        media = phone.mediaFiles,
        arrivals = MediaArrivals(),
        deviceId = { id },
        now = { pairing.now },
    )
    val transport = TlsTransport({ pairing.key }, PairingPhone.TIMEOUTS)
    val conflicts = SyncConflicts(phone.db, phone.tables, phone.writer)

    /** How often a sync brought something. */
    val broughtSomething = AtomicInteger()

    /** Made on first use, so that a pairing does not start a sync by itself. Small batches, to have several. */
    val sync: HouseholdSync by lazy {
        HouseholdSync(
            data = data,
            transport = transport,
            network = network,
            peers = pairing.peers,
            scope = scope,
            afterSync = { broughtSomething.incrementAndGet() },
            port = 0,
            batchSize = 3,
            findMillis = 100,
        )
    }

    /** Runs [block] while this phone listens. */
    suspend fun <T> listening(block: suspend () -> T): T = sync.whileListening {
        withTimeout(WAIT_MILLIS) { sync.listeningPort.first { it != null } }
        block()
    }

    /** Where it listens now. */
    fun address(): PeerAddress? = sync.listeningPort.value?.let { PeerAddress(PairingPhone.LOOPBACK, it) }

    /** [other] as this phone has paired it. */
    suspend fun deviceOf(other: SyncDevice): PairedDevice = pairing.peers.trusted.first().single { it.id == other.id }

    companion object {
        const val WAIT_MILLIS = 10_000L
    }
}

/** Finds the phones of one test where they listen now. */
class LoopbackNetwork : PeerNetwork {
    val devices: MutableList<SyncDevice> = CopyOnWriteArrayList()

    /** Where a phone is found instead of where it listens: e.g. a listener of the test with its key. */
    val elsewhere: MutableMap<String, PeerAddress> = ConcurrentHashMap()

    override suspend fun advertise(port: Int): Nothing = awaitCancellation()

    override suspend fun find(deviceIds: Set<String>, waitMillis: Long): Map<String, List<PeerAddress>> =
        deviceIds.associateWith { id ->
            listOfNotNull(elsewhere[id] ?: devices.firstOrNull { it.id == id }?.address())
        }
}

/**
 * The devices of one test. Inside [phones] in a `RuleChain`, so that their sync has stopped before the databases
 * are closed.
 */
class SyncDevices(private val phones: SyncPhones) : ExternalResource() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    val network = LoopbackNetwork()

    fun add(name: String): SyncDevice =
        SyncDevice(phones.pairingPhone(name), scope, network).also { network.devices += it }

    override fun after() {
        runBlocking { withTimeoutOrNull(SyncDevice.WAIT_MILLIS) { job.cancelAndJoin() } }
    }
}
