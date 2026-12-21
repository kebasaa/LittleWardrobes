package io.github.kebasaa.littlewardrobes.data.sync.discovery

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import java.io.Closeable
import java.net.InetAddress
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SYNC-07 with a fake network: the paired phones are found, remembered, and the lock is let go. */
@RunWith(RobolectricTestRunner::class)
class HouseholdDiscoveryTest {
    @get:Rule
    val phone = AppDatabaseRule(deviceId = OWN)

    private val network = FakeNetwork()
    private val locks = CountingLocks()
    private lateinit var discovery: HouseholdDiscovery

    private val paired = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun create() {
        discovery = HouseholdDiscovery(phone.db, network, locks, ownDeviceId = { OWN })
    }

    private suspend fun pair(deviceId: String) {
        phone.writer.add(phone.tables.devices, DeviceEntity(deviceId, "Phone", deviceId, paired))
    }

    private suspend fun householdId(): String = phone.db.householdDao().findCurrent()!!.id

    private suspend fun announce(deviceId: String, address: String = "192.168.1.20", port: Int = 40_123) {
        network.events.emit(
            ServiceEvent.Resolved(
                name = "Little Wardrobes $deviceId",
                addresses = listOf(InetAddress.getByName(address)),
                port = port,
                attributes = DiscoveryTxt.attributes(householdId(), deviceId).mapValues { it.value.toByteArray() },
            ),
        )
    }

    private suspend fun ReceiveTurbine<List<DiscoveredPeer>>.awaitUntil(
        predicate: (List<DiscoveredPeer>) -> Boolean,
    ): List<DiscoveredPeer> {
        while (true) {
            val peers = awaitItem()
            if (predicate(peers)) return peers
        }
    }

    @Test
    fun aPairedPhoneIsFoundAndItsAddressRemembered() = runTest {
        pair(ANNA)
        announce(ANNA)

        val peer = discovery.peers().first { it.isNotEmpty() }.single()

        assertEquals(ANNA, peer.deviceId)
        assertEquals(ANNA, peer.fingerprint)
        assertEquals(40_123, peer.port)
        assertEquals("192.168.1.20:40123", phone.db.syncPeerDao().findById(ANNA)?.lastSeenAddress)
        assertEquals(PeerAddress(InetAddress.getByName("192.168.1.20"), 40_123), discovery.lastSeen(ANNA))
    }

    @Test
    fun onlyTheAddressOfTheSyncPeerRowChanges() = runTest {
        val lastSync = Instant.parse("2026-12-20T08:00:00Z")
        phone.db.syncPeerDao().save(SyncPeerEntity(ANNA, lastSeenAddress = "192.168.1.5:1000", lastSyncAt = lastSync))
        pair(ANNA)
        announce(ANNA, address = "192.168.1.21")

        discovery.peers().first { it.isNotEmpty() }

        assertEquals(
            SyncPeerEntity(ANNA, lastSeenAddress = "192.168.1.21:40123", lastSyncAt = lastSync),
            phone.db.syncPeerDao().findById(ANNA),
        )
    }

    @Test
    fun aPhoneThatIsNotPairedIsNeitherListedNorRemembered() = runTest {
        pair(ANNA)
        announce(BEN)
        announce(ANNA)

        val peers = discovery.peers().first { it.isNotEmpty() }

        assertEquals(listOf(ANNA), peers.map { it.deviceId })
        assertNull(phone.db.syncPeerDao().findById(BEN))
        assertNull(discovery.lastSeen(BEN))
    }

    @Test
    fun aPhoneRevokedOrLostWhileLookingIsDropped() = runTest {
        pair(ANNA)
        pair(BEN)
        announce(ANNA)
        announce(BEN)

        discovery.peers().test {
            awaitUntil { it.size == 2 }

            phone.writer.update(phone.tables.devices, BEN) { it.copy(revokedAt = paired.plusSeconds(60)) }
            assertEquals(listOf(ANNA), awaitUntil { it.size < 2 }.map { it.deviceId })

            network.events.emit(ServiceEvent.Lost("Little Wardrobes $ANNA"))
            awaitUntil { it.isEmpty() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun theMulticastLockIsHeldOnlyWhileLooking() = runTest {
        pair(ANNA)
        announce(ANNA)

        discovery.peers().test {
            awaitUntil { it.isNotEmpty() }
            assertEquals(1, locks.held.get())
            assertEquals(1, network.browsing.get())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(0, locks.held.get())
        assertEquals(0, network.browsing.get())
    }

    @Test
    fun aCachedAddressOutsideTheHomeNetworkIsNotOffered() = runTest {
        phone.db.syncPeerDao().save(SyncPeerEntity(ANNA, lastSeenAddress = "8.8.8.8:40123"))
        assertNull(discovery.lastSeen(ANNA))
        phone.db.syncPeerDao().save(SyncPeerEntity(ANNA, lastSeenAddress = "not an address"))
        assertNull(discovery.lastSeen(ANNA))
    }

    @Test
    fun thePhoneIsAdvertisedOnceItHasAHousehold() = runTest {
        val advertising = launch { discovery.advertise(40_123) }
        pair(ANNA) // the first row makes the household

        val service = network.advertised.first { it.isNotEmpty() }.single()

        assertEquals(DiscoveryTxt.SERVICE_TYPE, service.type)
        assertEquals(40_123, service.port)
        assertEquals(mapOf("v" to "1", "h" to householdId(), "d" to OWN), service.attributes)
        // Nothing personal: not the name of a phone, only a part of the public device ID.
        assertEquals("Little Wardrobes 000000000000", service.name)
        assertEquals(1, locks.held.get())

        advertising.cancel()
        advertising.join()
        assertEquals(listOf(service), network.withdrawn.value)
        assertEquals(0, locks.held.get())
    }

    private class FakeNetwork : ServiceDiscovery {
        val events = MutableSharedFlow<ServiceEvent>(replay = 64)
        val browsing = AtomicInteger()
        val advertised = MutableStateFlow<List<LocalService>>(emptyList())
        val withdrawn = MutableStateFlow<List<LocalService>>(emptyList())

        override suspend fun advertise(service: LocalService): Nothing {
            advertised.update { it + service }
            try {
                awaitCancellation()
            } finally {
                withdrawn.update { it + service }
            }
        }

        override fun browse(serviceType: String): Flow<ServiceEvent> = events
            .onStart { browsing.incrementAndGet() }
            .onCompletion { browsing.decrementAndGet() }
    }

    private class CountingLocks : MulticastLocks {
        val held = AtomicInteger()

        override fun acquire(): Closeable {
            held.incrementAndGet()
            return Closeable { held.decrementAndGet() }
        }
    }

    private companion object {
        val OWN = "0".repeat(64)
        val ANNA = "a".repeat(64)
        val BEN = "b".repeat(64)
    }
}
