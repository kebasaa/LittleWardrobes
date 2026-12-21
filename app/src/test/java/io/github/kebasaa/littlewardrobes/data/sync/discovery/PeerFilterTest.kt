package io.github.kebasaa.littlewardrobes.data.sync.discovery

import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import java.net.InetAddress
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-07: only paired, non-revoked devices of this household, in the home network. */
class PeerFilterTest {
    private val household = "household-1"
    private val own = "0".repeat(64)
    private val anna = "a".repeat(64)
    private val ben = "b".repeat(64)
    private val paired = Instant.parse("2026-12-01T10:00:00Z")

    private val devices = listOf(
        DeviceEntity(own, "This phone", own, paired),
        DeviceEntity(anna, "Anna's phone", anna, paired),
        DeviceEntity(ben, "Ben's phone", ben, paired, revokedAt = paired.plusSeconds(60)),
    )

    private fun ip(text: String): InetAddress = InetAddress.getByName(text)

    private fun service(
        deviceId: String,
        addresses: List<String> = listOf("192.168.1.20"),
        port: Int = 40_123,
        householdId: String = household,
        name: String = "Little Wardrobes $deviceId",
    ) = ServiceEvent.Resolved(
        name = name,
        addresses = addresses.map(::ip),
        port = port,
        attributes = DiscoveryTxt.attributes(householdId, deviceId).mapValues { it.value.toByteArray() },
    )

    private fun trusted(vararg services: ServiceEvent.Resolved, householdId: String? = household) =
        PeerFilter.trusted(services.toList(), devices, householdId, own)

    @Test
    fun aPairedDeviceInTheHomeNetworkIsFound() {
        val peers = trusted(service(anna))
        assertEquals(listOf(DiscoveredPeer(anna, anna, listOf(ip("192.168.1.20")), 40_123)), peers)
        assertEquals("192.168.1.20:40123", peers.single().address.toString())
    }

    @Test
    fun theFingerprintIsTheOneThatIsPinned() {
        val pinned = "c".repeat(64)
        val devices = listOf(DeviceEntity(anna, "Anna's phone", pinned, paired))
        val peer = PeerFilter.trusted(listOf(service(anna)), devices, household, own).single()
        assertEquals(pinned, peer.fingerprint)
    }

    @Test
    fun revokedUnknownAndOwnDevicesAreLeftOut() {
        val stranger = "d".repeat(64)
        assertTrue(trusted(service(ben), service(stranger), service(own)).isEmpty())
    }

    @Test
    fun anotherHouseholdIsLeftOut() {
        assertTrue(trusted(service(anna, householdId = "household-2")).isEmpty())
    }

    @Test
    fun withoutAHouseholdNobodyIsTrusted() {
        assertTrue(trusted(service(anna), householdId = null).isEmpty())
    }

    @Test
    fun aRecordThatIsNotOursIsLeftOut() {
        val odd = ServiceEvent.Resolved("Printer", listOf(ip("192.168.1.30")), 631, mapOf("d" to anna.toByteArray()))
        assertTrue(trusted(odd).isEmpty())
    }

    @Test
    fun onlyAddressesInTheHomeNetworkAreKept() {
        assertTrue(trusted(service(anna, addresses = listOf("8.8.8.8", "2001:db8::1", "100.64.0.1"))).isEmpty())
        assertTrue(trusted(service(anna, addresses = listOf("127.0.0.1", "::1"))).isEmpty())
        assertTrue(trusted(service(anna, addresses = emptyList())).isEmpty())
        val mixed = trusted(service(anna, addresses = listOf("8.8.8.8", "10.0.0.7"))).single()
        assertEquals(listOf(ip("10.0.0.7")), mixed.addresses)
    }

    @Test
    fun ipv4ComesFirstAndLinkLocalIpv6Last() {
        val peer = trusted(service(anna, addresses = listOf("fe80::1", "fd00::7", "192.168.1.20", "192.168.1.20"))).single()
        assertEquals(listOf(ip("192.168.1.20"), ip("fd00::7"), ip("fe80::1")), peer.addresses)
    }

    @Test
    fun anInvalidPortIsLeftOut() {
        assertTrue(trusted(service(anna, port = 0)).isEmpty())
        assertTrue(trusted(service(anna, port = 70_000)).isEmpty())
    }

    @Test
    fun ofTwoServicesOfOneDeviceTheLaterOneCounts() {
        val old = service(anna, addresses = listOf("192.168.1.20"), name = "Little Wardrobes")
        val renamed = service(anna, addresses = listOf("192.168.1.21"), name = "Little Wardrobes (2)")
        assertEquals(listOf(ip("192.168.1.21")), trusted(old, renamed).single().addresses)
    }

    @Test
    fun peersAreOrderedByDeviceId() {
        val carla = "1".repeat(64)
        val devices = devices + DeviceEntity(carla, "Carla's phone", carla, paired)
        val peers = PeerFilter.trusted(listOf(service(anna), service(carla)), devices, household, own)
        assertEquals(listOf(carla, anna), peers.map { it.deviceId })
    }
}
