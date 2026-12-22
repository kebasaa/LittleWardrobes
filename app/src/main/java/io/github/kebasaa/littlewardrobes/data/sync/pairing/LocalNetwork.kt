package io.github.kebasaa.littlewardrobes.data.sync.pairing

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.transport.LocalAddresses
import java.net.Inet4Address
import java.net.InetAddress

/** Where this phone can be reached by the others of the household. */
fun interface LanAddressSource {
    /** Its IPv4 addresses in the home network; empty if it is in none. */
    fun addresses(): List<InetAddress>
}

/**
 * The addresses in the Wi-Fi (or wired) networks that the phone is in: not those of the mobile network or of a VPN,
 * where nobody of the household can reach it. The network that the phone uses for the internet can be one of those
 * (a VPN, also of an ad blocker, or mobile data while the Wi-Fi has no internet), so all are looked at.
 */
class WifiAddresses(context: Context) : LanAddressSource {
    private val appContext = context.applicationContext

    override fun addresses(): List<InetAddress> {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        // The one in use first: the other phone tries the addresses in this order.
        @Suppress("DEPRECATION") // The callbacks that replace it do not answer at once.
        val networks = (listOfNotNull(manager.activeNetwork) + manager.allNetworks).distinct()
        return networks.filter { isHome(manager.getNetworkCapabilities(it)) }
            .flatMap { manager.getLinkProperties(it)?.linkAddresses.orEmpty() }
            .map { it.address }
            .filter { it is Inet4Address && !it.isLoopbackAddress && LocalAddresses.isLocal(it) }
            .distinct()
    }

    private fun isHome(capabilities: NetworkCapabilities?): Boolean = capabilities != null &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
        (
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )
}

/** The name a phone has in the household's list until someone renames it. */
object DeviceNames {
    /** The name the owner gave the phone in its settings, else its model. */
    fun of(context: Context): String {
        val given = try {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        } catch (e: SecurityException) {
            null
        }
        return given?.let { PeerRepository.cleanName(it) }
            ?: PeerRepository.cleanName(Build.MODEL.orEmpty())
            ?: context.getString(R.string.sync_device_default_name)
    }
}
