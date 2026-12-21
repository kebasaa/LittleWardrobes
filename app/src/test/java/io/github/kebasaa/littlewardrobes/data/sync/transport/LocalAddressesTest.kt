package io.github.kebasaa.littlewardrobes.data.sync.transport

import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import org.junit.Assert.assertEquals
import org.junit.Test

/** SYNC-02: only private, link-local and loopback addresses. */
class LocalAddressesTest {
    private fun isLocal(address: String) = LocalAddresses.isLocal(InetAddress.getByName(address))

    @Test
    fun homeNetworkAddressesAreLocal() {
        listOf(
            "10.0.0.1", "10.255.255.254", "172.16.0.1", "172.31.255.1", "192.168.0.10", "192.168.178.23",
            "169.254.10.20", "127.0.0.1", "127.1.2.3", "::1", "fe80::1", "febf::1", "fd12:3456::1", "fc00::1",
        ).forEach { assertEquals(it, true, isLocal(it)) }
    }

    @Test
    fun otherAddressesAreNot() {
        listOf(
            "8.8.8.8", "1.1.1.1", "172.15.0.1", "172.32.0.1", "192.169.0.1", "169.255.0.1", "100.64.0.1",
            "11.0.0.1", "0.0.0.0", "224.0.0.251", "255.255.255.255", "::", "2001:db8::1", "2a00:1450::1",
            "fec0::1", "ff02::fb",
        ).forEach { assertEquals(it, false, isLocal(it)) }
    }

    /** As a dual-stack socket may give an IPv4 peer. */
    @Test
    fun mappedIpv4AddressesCountAsTheirIpv4() {
        fun mapped(a: Int, b: Int, c: Int, d: Int): InetAddress {
            val bytes = ByteArray(10) + byteArrayOf(-1, -1, a.toByte(), b.toByte(), c.toByte(), d.toByte())
            val noInterface: NetworkInterface? = null
            return Inet6Address.getByAddress(null, bytes, noInterface)
        }

        assertEquals(true, LocalAddresses.isLocal(mapped(192, 168, 1, 2)))
        assertEquals(false, LocalAddresses.isLocal(mapped(8, 8, 8, 8)))
    }

    @Test(expected = NonLocalAddressException::class)
    fun requireLocalThrowsForOthers() {
        LocalAddresses.requireLocal(InetAddress.getByName("8.8.4.4"))
    }
}
