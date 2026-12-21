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
 * The addresses of the network that the phone uses now, if it is a Wi-Fi (or wired) one: not those of the mobile
 * network, where nobody of the household can reach it.
 */
class WifiAddresses(context: Context) : LanAddressSource {
    private val appContext = context.applicationContext

    override fun addresses(): List<InetAddress> {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        val network = manager.activeNetwork ?: return emptyList()
        val capabilities = manager.getNetworkCapabilities(network) ?: return emptyList()
        val isHome = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (!isHome) return emptyList()
        val properties = manager.getLinkProperties(network) ?: return emptyList()
        return properties.linkAddresses
            .map { it.address }
            .filter { it is Inet4Address && !it.isLoopbackAddress && LocalAddresses.isLocal(it) }
    }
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
