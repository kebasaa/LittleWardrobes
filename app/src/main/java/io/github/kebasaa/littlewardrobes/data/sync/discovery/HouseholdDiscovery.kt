package io.github.kebasaa.littlewardrobes.data.sync.discovery

import android.content.Context
import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceIdentity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.withContext

/**
 * Finding the household's phones on the Wi-Fi (work_plan.md B8 "Discovery", SYNC-07), for the sync of
 * WP-9.4, which decides when it runs. Nothing here connects to anyone.
 *
 * - [advertise] while this phone's TLS listener runs, with its port.
 * - [peers] while looking for others; each one found is remembered in `SyncPeer.lastSeenAddress`
 *   ([lastSeen]), so that it can be tried directly when discovery finds nothing.
 *
 * Both hold a Wi-Fi multicast lock while they run: without it many phones drop DNS-SD's packets, also
 * the questions that an advertised phone must answer. No log has a device ID or an address.
 *
 * The paired devices are read from `DeviceDao` (rows not revoked); only `SyncPeer.lastSeenAddress` is
 * written, the other columns of the row are kept.
 */
class HouseholdDiscovery(
    private val database: AppDatabase,
    private val network: ServiceDiscovery,
    private val multicast: MulticastLocks,
    /** This phone's device ID; may read a file, so it is called on [io]. */
    private val ownDeviceId: () -> String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Advertises this phone at [port] (`TlsTransport.TlsListener.port`) until the caller is cancelled.
     * Follows the household: on a phone that has none yet, nothing is advertised until it has one, and
     * after joining another household the new ID is advertised. Throws [DiscoveryException] if the
     * platform refuses.
     */
    suspend fun advertise(port: Int): Nothing {
        require(port in 1..65_535) { "Not a port: $port" }
        val own = withContext(io) { ownDeviceId() }
        val lock = multicast.acquire()
        try {
            database.householdDao().observeCurrent()
                .map { it?.id }
                .distinctUntilChanged()
                .collectLatest { householdId ->
                    val attributes = householdId?.let { DiscoveryTxt.attributes(it, own) }
                    // Only what other phones would accept; an ID of another form is not advertised.
                    if (attributes != null && DiscoveryTxt.parse(attributes.encoded()) != null) {
                        network.advertise(LocalService(serviceName(own), DiscoveryTxt.SERVICE_TYPE, port, attributes))
                    }
                }
            awaitCancellation()
        } finally {
            lock.close()
        }
    }

    /**
     * The phones of the household found on the network, for as long as the flow is collected: a new
     * list whenever one is found, changes its address, is lost, or is paired or revoked here. Starts
     * with an empty list. Throws [DiscoveryException] if discovery cannot start.
     */
    fun peers(): Flow<List<DiscoveredPeer>> = flow {
        val own = withContext(io) { ownDeviceId() }
        multicast.acquire().use {
            val services = network.browse(DiscoveryTxt.SERVICE_TYPE)
                .scan(LinkedHashMap<String, ServiceEvent.Resolved>()) { found, event ->
                    LinkedHashMap(found).apply {
                        remove(event.name) // a service that is resolved again counts as the latest one
                        if (event is ServiceEvent.Resolved) put(event.name, event)
                    }
                }
            val trusted = combine(
                services,
                database.deviceDao().observeAll(),
                database.householdDao().observeCurrent(),
            ) { found, devices, household ->
                PeerFilter.trusted(found.values, devices, household?.id, own)
            }
            emitAll(trusted.distinctUntilChanged().onEach { remember(it) })
        }
    }

    /** Where [deviceId] was last found, or null if it never was (or the address is not usable here). */
    suspend fun lastSeen(deviceId: String): PeerAddress? {
        val address = PeerAddress.parse(database.syncPeerDao().findById(deviceId)?.lastSeenAddress) ?: return null
        return address.takeIf { PeerFilter.usable(listOf(it.address)).isNotEmpty() }
    }

    /** Writes the address of each peer that has a new one, keeping the rest of its `SyncPeer` row. */
    private suspend fun remember(peers: List<DiscoveredPeer>) {
        for (peer in peers) {
            val address = peer.address.toString()
            database.withTransaction {
                val dao = database.syncPeerDao()
                val row = dao.findById(peer.deviceId)
                if (row?.lastSeenAddress != address) {
                    dao.save((row ?: SyncPeerEntity(deviceId = peer.deviceId)).copy(lastSeenAddress = address))
                }
            }
        }
    }

    companion object {
        fun create(context: Context, database: AppDatabase, identity: DeviceIdentity): HouseholdDiscovery =
            HouseholdDiscovery(
                database = database,
                network = NsdServiceDiscovery.create(context),
                multicast = WifiMulticastLocks(context),
                ownDeviceId = identity::deviceId,
            )

        /**
         * The DNS-SD name of this phone: unique in the household and nothing personal (not the phone's
         * name). The platform adds a number if another service has it already.
         */
        fun serviceName(deviceId: String): String = "Little Wardrobes ${deviceId.take(NAME_ID_CHARACTERS)}"

        private const val NAME_ID_CHARACTERS = 12

        private fun Map<String, String>.encoded(): Map<String, ByteArray?> =
            mapValues { it.value.toByteArray(Charsets.UTF_8) }
    }
}
