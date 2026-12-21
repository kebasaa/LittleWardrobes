package io.github.kebasaa.littlewardrobes.data.sync.transport

import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

/**
 * How long a connection waits, in milliseconds.
 *
 * @property connectMillis for the TCP connection.
 * @property handshakeMillis for the TLS handshake and the listener's answer to it.
 * @property readMillis for each frame (while a whole frame does not arrive), once connected.
 * @property writeMillis for sending one frame; past it, the connection is closed.
 */
data class TransportTimeouts(
    val connectMillis: Int = 10_000,
    val handshakeMillis: Int = 15_000,
    val readMillis: Int = 60_000,
    val writeMillis: Long = 60_000,
)

/**
 * TLS 1.3 (work_plan.md B1); TLS 1.2 only where the phone has no 1.3 (Android 8 and 9), with
 * forward secrecy and authenticated encryption alone. Both sides authenticate.
 *
 * Conscrypt (Android) always enables its TLS 1.3 suites and ignores them in the list; JSSE (the
 * JVM of the tests) needs them there.
 */
internal object TlsSettings {
    private val PROTOCOLS = listOf("TLSv1.3", "TLSv1.2")

    private val CIPHER_SUITES = listOf(
        "TLS_AES_128_GCM_SHA256",
        "TLS_AES_256_GCM_SHA384",
        "TLS_CHACHA20_POLY1305_SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
        "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
    )

    fun apply(socket: SSLSocket) {
        chosen(PROTOCOLS, socket.supportedProtocols)?.let { socket.enabledProtocols = it }
        chosen(CIPHER_SUITES, socket.supportedCipherSuites)?.let { socket.enabledCipherSuites = it }
    }

    fun apply(server: SSLServerSocket) {
        chosen(PROTOCOLS, server.supportedProtocols)?.let { server.enabledProtocols = it }
        chosen(CIPHER_SUITES, server.supportedCipherSuites)?.let { server.enabledCipherSuites = it }
        server.needClientAuth = true
    }

    /** The wanted ones that are supported, in order; null (keep the defaults) if none is. */
    private fun chosen(wanted: List<String>, supported: Array<String>): Array<String>? {
        val available = supported.toSet()
        return wanted.filter { it in available }.takeIf { it.isNotEmpty() }?.toTypedArray()
    }
}
