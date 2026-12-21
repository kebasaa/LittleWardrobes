package io.github.kebasaa.littlewardrobes.data.sync.discovery

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.flow.Flow

/**
 * DNS-SD on the local network, as [HouseholdDiscovery] needs it. In the app [NsdServiceDiscovery]
 * (the platform's `NsdManager`); in tests a fake, so that they need no network.
 */
interface ServiceDiscovery {
    /**
     * Advertises [service] until the caller is cancelled, and then withdraws it. Throws
     * [DiscoveryException] if the platform refuses it.
     */
    suspend fun advertise(service: LocalService): Nothing

    /**
     * The services of [serviceType] on the network, for as long as the flow is collected: each one when
     * it is resolved (again when it changes), and when it is gone. Throws [DiscoveryException] if
     * discovery cannot start.
     */
    fun browse(serviceType: String): Flow<ServiceEvent>
}

/** A service of this phone, for [ServiceDiscovery.advertise]. */
data class LocalService(
    val name: String,
    val type: String,
    val port: Int,
    val attributes: Map<String, String>,
)

/** What [ServiceDiscovery.browse] learns about a service, known by its [name]. */
sealed interface ServiceEvent {
    val name: String

    /** Found and resolved: as the network says, nothing checked yet. */
    class Resolved(
        override val name: String,
        val addresses: List<InetAddress>,
        val port: Int,
        /** The TXT record; a value is null for a key without one. */
        val attributes: Map<String, ByteArray?>,
    ) : ServiceEvent

    class Lost(override val name: String) : ServiceEvent
}

/** The platform's discovery failed; [errorCode] is one of `NsdManager.FAILURE_…`. */
class DiscoveryException(val errorCode: Int) : IOException("Network service discovery failed ($errorCode)")

/**
 * A Wi-Fi multicast lock (`WifiManager.MulticastLock`): without one, many phones drop the multicast
 * packets of DNS-SD to save power. Each [acquire] is released by closing what it returns, once.
 */
fun interface MulticastLocks {
    fun acquire(): Closeable
}
