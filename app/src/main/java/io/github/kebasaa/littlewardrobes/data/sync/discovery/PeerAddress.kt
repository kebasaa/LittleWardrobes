package io.github.kebasaa.littlewardrobes.data.sync.discovery

import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.net.UnknownHostException

/**
 * Where a peer was last seen, as kept in `SyncPeer.lastSeenAddress`: `192.168.1.20:40123`, or
 * `[fe80::1%wlan0]:40123` for IPv6. [parse] reads numbers only and never asks a name server.
 */
data class PeerAddress(val address: InetAddress, val port: Int) {
    override fun toString(): String {
        val host = address.hostAddress ?: return ""
        return if (address is Inet6Address) "[$host]:$port" else "$host:$port"
    }

    companion object {
        /** Null if [text] is not of that form, or the network of a link-local address is not known here. */
        fun parse(text: String?): PeerAddress? {
            if (text == null || text.length > MAX_LENGTH) return null
            val colon = text.lastIndexOf(':')
            if (colon < 0) return null
            val port = text.substring(colon + 1).takeIf { it.length in 1..5 && it.all(::isAsciiDigit) }?.toInt()
            if (port == null || port !in 1..65_535) return null
            val host = text.substring(0, colon)
            val address = if (host.startsWith('[') && host.endsWith(']')) {
                ipv6(host.substring(1, host.length - 1))
            } else {
                ipv4(host)?.let { InetAddress.getByAddress(it) }
            }
            return address?.let { PeerAddress(it, port) }
        }

        private fun ipv4(text: String): ByteArray? {
            val parts = text.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            parts.forEachIndexed { i, part ->
                if (part.length !in 1..3 || !part.all(::isAsciiDigit)) return null
                val value = part.toInt()
                if (value > 255) return null
                bytes[i] = value.toByte()
            }
            return bytes
        }

        private fun ipv6(text: String): InetAddress? {
            val scope = text.substringAfter('%', "")
            val bytes = ipv6Bytes(text.substringBefore('%')) ?: return null
            try {
                return when {
                    '%' !in text -> InetAddress.getByAddress(bytes)
                    scope.isNotEmpty() && scope.length <= 5 && scope.all(::isAsciiDigit) ->
                        Inet6Address.getByAddress(null, bytes, scope.toInt())
                    isInterfaceName(scope) ->
                        Inet6Address.getByAddress(null, bytes, NetworkInterface.getByName(scope) ?: return null)
                    else -> null
                }
            } catch (e: UnknownHostException) {
                return null
            } catch (e: SocketException) {
                return null
            }
        }

        /** The 16 bytes of an IPv6 address in hex groups, with at most one `::`. */
        private fun ipv6Bytes(text: String): ByteArray? {
            val halves = text.split("::")
            if (halves.size > 2) return null
            fun groups(part: String) = if (part.isEmpty()) emptyList() else part.split(':')
            val head = groups(halves[0])
            val tail = if (halves.size == 2) groups(halves[1]) else emptyList()
            val missing = GROUPS - head.size - tail.size
            if (if (halves.size == 2) missing < 1 else missing != 0) return null
            val words = head + List(if (halves.size == 2) missing else 0) { "0" } + tail
            val bytes = ByteArray(GROUPS * 2)
            words.forEachIndexed { i, word ->
                if (word.length !in 1..4 || !word.all { isAsciiDigit(it) || it.lowercaseChar() in 'a'..'f' }) return null
                val value = word.toInt(16)
                bytes[2 * i] = (value shr 8).toByte()
                bytes[2 * i + 1] = value.toByte()
            }
            return bytes
        }

        private const val GROUPS = 8
        private const val MAX_LENGTH = 100
    }
}

private fun isAsciiDigit(char: Char): Boolean = char in '0'..'9'

/** Such as `wlan0`: a network on this phone, never a name to look up. */
private fun isInterfaceName(text: String): Boolean =
    text.length in 1..32 && text.all { isAsciiDigit(it) || it.lowercaseChar() in 'a'..'z' || it in "._-" }
