package io.github.kebasaa.littlewardrobes.data.sync.discovery

import android.content.Context
import android.net.wifi.WifiManager
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * [MulticastLocks] of the platform. Needs `CHANGE_WIFI_MULTICAST_STATE` (in the manifest). Each
 * [acquire] has a lock of its own, not reference-counted, so that closing it twice does no harm.
 * Without Wi-Fi (no `WifiManager`) there is nothing to hold.
 */
class WifiMulticastLocks(context: Context) : MulticastLocks {
    // The application context: a WifiManager of an Activity leaks it on older Android versions.
    private val wifi: WifiManager? = context.applicationContext.getSystemService(WifiManager::class.java)

    override fun acquire(): Closeable {
        val lock = wifi?.createMulticastLock(TAG) ?: return Closeable {}
        lock.setReferenceCounted(false)
        lock.acquire()
        val released = AtomicBoolean(false)
        return Closeable {
            if (released.compareAndSet(false, true) && lock.isHeld) lock.release()
        }
    }

    private companion object {
        const val TAG = "littlewardrobes-discovery"
    }
}
