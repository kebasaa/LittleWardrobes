package io.github.kebasaa.littlewardrobes.data.sync.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import java.net.InetAddress
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [ServiceDiscovery] with the platform's `NsdManager` (minSdk 26).
 *
 * - Advertising: `registerService`, withdrawn with `unregisterService`.
 * - Discovery: `discoverServices`. A found service is resolved for its addresses, port and TXT record:
 *   from Android 14 (API 34) with `registerServiceInfoCallback`, which also tells of later changes and
 *   resolves several at once; before it with `resolveService` (deprecated in 34), one at a time, since
 *   those versions refuse a second one while one runs (`FAILURE_ALREADY_ACTIVE`).
 *
 * Every call gets new listeners: the platform refuses a listener that is still in use.
 */
class NsdServiceDiscovery(private val nsd: NsdManager?) : ServiceDiscovery {
    override suspend fun advertise(service: LocalService): Nothing {
        val manager = nsd ?: throw DiscoveryException(NsdManager.FAILURE_INTERNAL_ERROR)
        val info = NsdServiceInfo()
        info.serviceName = service.name
        info.serviceType = service.type
        info.port = service.port
        for ((key, value) in service.attributes) info.setAttribute(key, value)
        val failed = CompletableDeferred<Int>()
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                failed.complete(errorCode)
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            throw DiscoveryException(failed.await())
        } finally {
            // A refused registration needs no withdrawal; the platform would throw for it.
            if (!failed.isCompleted) ignoreRefusal { manager.unregisterService(listener) }
        }
    }

    override fun browse(serviceType: String): Flow<ServiceEvent> = callbackFlow {
        val manager = nsd ?: throw DiscoveryException(NsdManager.FAILURE_INTERNAL_ERROR)
        val resolver: Resolver = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            CallbackResolver(manager, this)
        } else {
            QueueResolver(manager, this)
        }
        val started = AtomicBoolean(true)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit

            override fun onStartDiscoveryFailed(type: String, errorCode: Int) {
                started.set(false)
                close(DiscoveryException(errorCode))
            }

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolver.found(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName ?: return
                resolver.lost(name)
                trySend(ServiceEvent.Lost(name))
            }
        }
        manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            resolver.stop()
            // After a failed start there is nothing to stop, and the platform would throw.
            if (started.get()) ignoreRefusal { manager.stopServiceDiscovery(listener) }
        }
    }.buffer(Channel.UNLIMITED)

    /** Resolves the services that discovery finds, and sends them to the flow. */
    private interface Resolver {
        fun found(service: NsdServiceInfo)

        fun lost(name: String)

        fun stop()
    }

    /** Before Android 14: `resolveService`, one after the other. */
    private class QueueResolver(
        private val nsd: NsdManager,
        private val scope: ProducerScope<ServiceEvent>,
    ) : Resolver {
        private val queue = Channel<NsdServiceInfo>(Channel.UNLIMITED)

        /** Found and not lost since; a resolution that ends after the loss is not sent. */
        private val present = HashSet<String>()

        init {
            scope.launch {
                for (service in queue) {
                    val resolved = resolve(service) ?: continue
                    val name = service.serviceName ?: continue
                    if (synchronized(present) { name in present }) {
                        @Suppress("DEPRECATION") // getHostAddresses is from API 34
                        val addresses = listOfNotNull(resolved.host)
                        scope.send(resolvedEvent(name, resolved, addresses))
                    }
                }
            }
        }

        override fun found(service: NsdServiceInfo) {
            val name = service.serviceName ?: return
            synchronized(present) { present += name }
            queue.trySend(service)
        }

        override fun lost(name: String) {
            synchronized(present) { present -= name }
        }

        override fun stop() {
            queue.close()
        }

        /** Null if it failed or took too long. Retried while another resolution is still running. */
        private suspend fun resolve(service: NsdServiceInfo): NsdServiceInfo? {
            repeat(RESOLVE_ATTEMPTS) {
                val result = withTimeoutOrNull(RESOLVE_TIMEOUT_MILLIS) { resolveOnce(service) } ?: return null
                when {
                    result.resolved != null -> return result.resolved
                    result.errorCode != NsdManager.FAILURE_ALREADY_ACTIVE -> return null
                    else -> delay(RESOLVE_RETRY_MILLIS)
                }
            }
            return null
        }

        @Suppress("DEPRECATION") // resolveService: replaced by registerServiceInfoCallback in API 34
        private suspend fun resolveOnce(service: NsdServiceInfo): Resolution =
            suspendCancellableCoroutine { continuation ->
                // A callback after a time-out finds the continuation cancelled, and resume does nothing.
                val listener = object : NsdManager.ResolveListener {
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        continuation.resume(Resolution(serviceInfo, 0))
                    }

                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        continuation.resume(Resolution(null, errorCode))
                    }
                }
                try {
                    nsd.resolveService(service, listener)
                } catch (e: IllegalArgumentException) {
                    continuation.resume(Resolution(null, NsdManager.FAILURE_INTERNAL_ERROR))
                }
            }

        private class Resolution(val resolved: NsdServiceInfo?, val errorCode: Int)
    }

    /** From Android 14: one `ServiceInfoCallback` per service, until it is lost or discovery stops. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private class CallbackResolver(
        private val nsd: NsdManager,
        private val scope: ProducerScope<ServiceEvent>,
    ) : Resolver {
        private val callbacks = HashMap<String, NsdManager.ServiceInfoCallback>()

        // The callbacks only hand the events to the flow's channel, so they may run on the platform's thread.
        private val direct = Executor { it.run() }

        override fun found(service: NsdServiceInfo) {
            val name = service.serviceName ?: return
            synchronized(callbacks) {
                if (name in callbacks) return
                val callback = callbackFor(name)
                callbacks[name] = callback
                try {
                    nsd.registerServiceInfoCallback(service, direct, callback)
                } catch (e: IllegalArgumentException) {
                    callbacks.remove(name)
                }
            }
        }

        override fun lost(name: String) {
            val callback = synchronized(callbacks) { callbacks.remove(name) } ?: return
            ignoreRefusal { nsd.unregisterServiceInfoCallback(callback) }
        }

        override fun stop() {
            val all = synchronized(callbacks) { callbacks.values.toList().also { callbacks.clear() } }
            all.forEach { ignoreRefusal { nsd.unregisterServiceInfoCallback(it) } }
        }

        private fun callbackFor(name: String) = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                synchronized(callbacks) { if (callbacks[name] === this) callbacks.remove(name) }
            }

            override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                scope.trySend(resolvedEvent(name, serviceInfo, serviceInfo.hostAddresses))
            }

            override fun onServiceLost() {
                scope.trySend(ServiceEvent.Lost(name))
            }

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
    }

    companion object {
        /** `NsdManager` connects to its service when it is created, and throws if it cannot: then nothing is found. */
        fun create(context: Context): NsdServiceDiscovery {
            val manager = try {
                context.applicationContext.getSystemService(NsdManager::class.java)
            } catch (e: RuntimeException) {
                null
            }
            return NsdServiceDiscovery(manager)
        }
    }
}

private const val RESOLVE_ATTEMPTS = 5
private const val RESOLVE_TIMEOUT_MILLIS = 10_000L
private const val RESOLVE_RETRY_MILLIS = 500L

private fun resolvedEvent(name: String, info: NsdServiceInfo, addresses: List<InetAddress>) =
    ServiceEvent.Resolved(
        name = name,
        addresses = addresses.toList(),
        port = info.port,
        attributes = HashMap<String, ByteArray?>(info.attributes ?: emptyMap()),
    )

/** The platform throws `IllegalArgumentException` for a listener that is not (or no longer) in use. */
private fun ignoreRefusal(block: () -> Unit) {
    try {
        block()
    } catch (e: IllegalArgumentException) {
        // Already stopped: nothing to do.
    }
}
