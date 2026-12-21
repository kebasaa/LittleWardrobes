package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.sync.discovery.DiscoveredPeer
import io.github.kebasaa.littlewardrobes.data.sync.discovery.HouseholdDiscovery
import io.github.kebasaa.littlewardrobes.data.sync.discovery.PeerAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/** How the sync finds the other phones and is found by them: DNS-SD in the app ([DiscoveryNetwork]), fixed in tests. */
interface PeerNetwork {
    /** Lets the other phones find this one at [port] until cancelled. Never throws: without Wi-Fi it just waits. */
    suspend fun advertise(port: Int): Nothing

    /**
     * Where the phones [deviceIds] may be, best first, looking for at most [waitMillis]. A phone that is not found
     * is tried where it was last seen; one never seen has no addresses.
     */
    suspend fun find(deviceIds: Set<String>, waitMillis: Long): Map<String, List<PeerAddress>>

    /** The phones of the household on the network, a new list whenever it changes; while it is collected. */
    fun watch(): Flow<Map<String, List<PeerAddress>>>
}

/** [PeerNetwork] with `HouseholdDiscovery` (WP-9.3). */
class DiscoveryNetwork(private val discovery: HouseholdDiscovery) : PeerNetwork {
    override suspend fun advertise(port: Int): Nothing {
        try {
            discovery.advertise(port)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No Wi-Fi, or the platform refused (DiscoveryException, or an error of NsdManager itself): the others
            // can still try where they last saw this phone.
        }
        awaitCancellation()
    }

    override suspend fun find(deviceIds: Set<String>, waitMillis: Long): Map<String, List<PeerAddress>> {
        var found: List<DiscoveredPeer> = emptyList()
        try {
            withTimeoutOrNull(waitMillis) {
                discovery.peers().first { peers ->
                    found = peers
                    peers.map { it.deviceId }.containsAll(deviceIds)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Discovery cannot start, e.g. without Wi-Fi: only the addresses seen before.
        }
        return deviceIds.associateWith { id ->
            (addressesOf(found, id) + listOfNotNull(discovery.lastSeen(id))).distinct()
        }
    }

    override fun watch(): Flow<Map<String, List<PeerAddress>>> = discovery.peers().map { peers ->
        peers.map { it.deviceId }.distinct().associateWith { addressesOf(peers, it) }
    }

    private fun addressesOf(peers: List<DiscoveredPeer>, deviceId: String): List<PeerAddress> =
        peers.filter { it.deviceId == deviceId }.flatMap { peer -> peer.addresses.map { PeerAddress(it, peer.port) } }
}
