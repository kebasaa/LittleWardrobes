package io.github.kebasaa.littlewardrobes.data.sync.transport

import java.io.IOException
import java.net.InetAddress

/**
 * Sync stays in the home network (SYNC-02): a peer is contacted, or accepted, only at a private,
 * link-local or loopback address.
 *
 * - IPv4: 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16, 169.254.0.0/16, 127.0.0.0/8.
 * - IPv6: ::1, fe80::/10, fc00::/7 (unique local), and IPv4-mapped forms of the ranges above.
 *
 * Not: public addresses, the carrier range 100.64.0.0/10, the unspecified, multicast and
 * broadcast addresses.
 */
object LocalAddresses {
    fun isLocal(address: InetAddress): Boolean {
        val bytes = address.address
        return when (bytes.size) {
            IPV4_BYTES -> isLocalIpv4(bytes, 0)
            IPV6_BYTES -> isLocalIpv6(bytes)
            else -> false
        }
    }

    /** Throws [NonLocalAddressException] unless [address] [isLocal]. */
    fun requireLocal(address: InetAddress) {
        if (!isLocal(address)) throw NonLocalAddressException()
    }

    private fun isLocalIpv4(bytes: ByteArray, offset: Int): Boolean {
        val first = bytes.unsigned(offset)
        val second = bytes.unsigned(offset + 1)
        return first == 10 ||
            (first == 172 && second in 16..31) ||
            (first == 192 && second == 168) ||
            (first == 169 && second == 254) ||
            first == 127
    }

    private fun isLocalIpv6(bytes: ByteArray): Boolean {
        val zerosUpTo = (0 until IPV6_BYTES).firstOrNull { bytes[it].toInt() != 0 } ?: IPV6_BYTES
        if (zerosUpTo == IPV6_BYTES - 1 && bytes.unsigned(IPV6_BYTES - 1) == 1) return true // ::1
        if (zerosUpTo >= 10 && bytes.unsigned(10) == 0xff && bytes.unsigned(11) == 0xff) {
            return isLocalIpv4(bytes, 12) // ::ffff:a.b.c.d
        }
        val first = bytes.unsigned(0)
        val second = bytes.unsigned(1)
        return (first == 0xfe && (second and 0xc0) == 0x80) || (first and 0xfe) == 0xfc
    }

    private fun ByteArray.unsigned(index: Int): Int = this[index].toInt() and 0xff

    private const val IPV4_BYTES = 4
    private const val IPV6_BYTES = 16
}

/** The address of a peer is not in the home network ([LocalAddresses]). */
class NonLocalAddressException : IOException("Only addresses in the local network are allowed")
