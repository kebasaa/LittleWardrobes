package io.github.kebasaa.littlewardrobes.data.sync.discovery

import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.sync.transport.LocalAddresses
import java.net.Inet4Address
import java.net.InetAddress

/**
 * A phone of the household that was found on the network: a candidate for a sync. Whether it really is
 * that phone is decided by the TLS handshake: connect with `PeerTrust.only(fingerprint)`.
 */
data class DiscoveredPeer(
    val deviceId: String,
    /** The pinned certificate fingerprint of its `Device` row. */
    val fingerprint: String,
    /** In the home network only ([LocalAddresses]), best first: IPv4, then IPv6, link-local last. Never empty. */
    val addresses: List<InetAddress>,
    val port: Int,
) {
    /** Where to try first. */
    val address: PeerAddress get() = PeerAddress(addresses.first(), port)
}

/**
 * Which of the services found are phones to sync with (work_plan.md B8 "Discovery"): a TXT record of
 * this app ([DiscoveryTxt]), of this household, of a paired device that is not revoked and not this
 * phone, at an address in the home network and a valid port. Everything else is left out without a
 * word: anyone on the Wi-Fi may advertise anything.
 */
object PeerFilter {
    /**
     * @param services as resolved, in order: of two services of the same device the later one counts.
     * @param devices the `Device` rows (`DeviceDao.observeAll`, revoked ones included).
     * @param householdId this phone's household, null if it has none yet (then nobody is trusted).
     * @return one peer per device, ordered by device ID.
     */
    fun trusted(
        services: Collection<ServiceEvent.Resolved>,
        devices: List<DeviceEntity>,
        householdId: String?,
        ownDeviceId: String,
    ): List<DiscoveredPeer> {
        if (householdId == null) return emptyList()
        val paired = devices.filter { it.revokedAt == null && it.id != ownDeviceId }.associateBy { it.id }
        val peers = LinkedHashMap<String, DiscoveredPeer>()
        for (service in services) {
            val advertisement = DiscoveryTxt.parse(service.attributes) ?: continue
            if (advertisement.householdId != householdId) continue
            val device = paired[advertisement.deviceId] ?: continue
            if (service.port !in PORTS) continue
            val addresses = usable(service.addresses)
            if (addresses.isEmpty()) continue
            peers.remove(device.id)
            peers[device.id] = DiscoveredPeer(device.id, device.certificateFingerprint, addresses, service.port)
        }
        return peers.values.sortedBy { it.deviceId }
    }

    /** The addresses in the home network, without loopback (that would be this phone), best first. */
    fun usable(addresses: List<InetAddress>): List<InetAddress> = addresses
        .filter { LocalAddresses.isLocal(it) && !it.isLoopbackAddress }
        .distinct()
        .sortedBy { rank(it) }

    private fun rank(address: InetAddress): Int = when {
        address is Inet4Address -> 0
        address.isLinkLocalAddress -> 2
        else -> 1
    }

    private val PORTS = 1..65_535
}
