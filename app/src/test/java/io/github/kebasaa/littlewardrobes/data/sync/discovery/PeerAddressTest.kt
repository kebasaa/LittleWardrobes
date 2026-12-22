package io.github.kebasaa.littlewardrobes.data.sync.discovery

import java.net.Inet6Address
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The address cache in `SyncPeer.lastSeenAddress`. */
class PeerAddressTest {
    private fun ip(text: String): InetAddress = InetAddress.getByName(text)

    @Test
    fun anIpv4AddressIsWrittenAndReadBack() {
        val address = PeerAddress(ip("192.168.1.20"), 40_123)
        assertEquals("192.168.1.20:40123", address.toString())
        assertEquals(address, PeerAddress.parse("192.168.1.20:40123"))
    }

    @Test
    fun anIpv6AddressIsInBrackets() {
        val address = PeerAddress(ip("fd00::7"), 40_123)
        assertEquals(address, PeerAddress.parse(address.toString()))
        assertEquals(address, PeerAddress.parse("[fd00::7]:40123"))
        assertEquals(address, PeerAddress.parse("[fd00:0:0:0:0:0:0:7]:40123"))
        assertEquals(PeerAddress(ip("::1"), 1), PeerAddress.parse("[::1]:1"))
    }

    @Test
    fun aLinkLocalAddressKeepsItsScope() {
        val bytes = ip("fe80::1").address
        val scoped = Inet6Address.getByAddress(null, bytes, 3)
        val parsed = checkNotNull(PeerAddress.parse(PeerAddress(scoped, 40_123).toString()))
        assertEquals(3, (parsed.address as Inet6Address).scopeId)
        assertEquals(40_123, parsed.port)
    }

    @Test
    fun anythingElseIsNull() {
        listOf(
            null, "", "192.168.1.20", "192.168.1.20:", "192.168.1.20:0", "192.168.1.20:65536", "192.168.1.20:4x",
            "192.168.1:40123", "192.168.1.256:40123", "1.2.3.4.5:40123", "fd00::7:40123", "[fd00::7]",
            "[fd00::7::1]:40123", "[1:2:3:4:5:6:7:8:9]:40123", "[1:2:3:4:5:6:7]:40123", "[12345::1]:40123",
            "[fe80::1%]:40123", "[fe80::1%no such network]:40123", "localhost:40123", "example.com:40123",
            "[example.com]:40123", "१९२.१६८.१.२०:40123",
        ).forEach { assertNull(it, PeerAddress.parse(it)) }
    }
}
