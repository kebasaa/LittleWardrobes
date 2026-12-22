package io.github.kebasaa.littlewardrobes.data.sync.transport

import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceKey
import io.github.kebasaa.littlewardrobes.data.sync.identity.Fingerprints
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlinx.serialization.json.Json

/**
 * TLS between the devices of a household on platform sockets (work_plan.md B1, B8 "Transport"):
 * both sides present their device certificate, each accepts only what its [PeerTrust] pins, and
 * only at local addresses ([LocalAddresses]). A connection carries length-prefixed JSON frames
 * ([FrameConnection]).
 *
 * A connection exists only once both sides have accepted each other: the listener answers a good
 * handshake with an empty frame, which [connect] waits for. (With TLS 1.3 the client finishes its
 * handshake before the listener has checked the client's certificate.)
 *
 * Blocking; use it from a background thread. [key] is asked for each connection and may throw
 * [IOException] (`DeviceIdentity.key`). Each connection gets its own `SSLContext`, so no TLS session
 * is resumed from an earlier one.
 */
class TlsTransport(
    private val key: () -> DeviceKey,
    private val timeouts: TransportTimeouts = TransportTimeouts(),
    private val maxFrameBytes: Int = DEFAULT_MAX_FRAME_BYTES,
    private val json: Json = DEFAULT_JSON,
) {
    /**
     * Connects to the device at [address] and [port] that [trust] accepts. Throws
     * [NonLocalAddressException] for an address outside the home network, before any connection;
     * [PeerRefusedException] if the right device is there but refuses this one (as far as that can be told: not
     * with TLS 1.2, nor if the connection was reset first); any other [IOException] if it cannot connect or either
     * side refuses the other.
     */
    fun connect(address: InetAddress, port: Int, trust: PeerTrust): FrameConnection {
        LocalAddresses.requireLocal(address)
        val context = context(trust)
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(address, port), timeouts.connectMillis)
        } catch (e: Throwable) {
            closeQuietly(plain)
            throw e
        }
        val socket = try {
            context.socketFactory.createSocket(plain, address.hostAddress, port, true) as SSLSocket
        } catch (e: Throwable) {
            closeQuietly(plain)
            throw e
        }
        try {
            TlsSettings.apply(socket)
            socket.soTimeout = timeouts.handshakeMillis
            socket.startHandshake()
            val connection = FrameConnection(socket, verifiedPeer(socket, trust), timeouts, maxFrameBytes, json)
            try {
                connection.awaitAccepted()
            } catch (e: SSLException) {
                throw PeerRefusedException(e)
            }
            socket.soTimeout = timeouts.readMillis
            return connection
        } catch (e: Throwable) {
            closeQuietly(socket)
            throw e
        }
    }

    /**
     * Listens on [port] (0: any free one, see [TlsListener.port]) of [bindAddress] (null: all
     * interfaces) for devices that [trust] accepts. [onRefused] hears of each connection that was
     * refused (address, handshake, pin); it must not block.
     */
    fun listen(
        trust: PeerTrust,
        port: Int = 0,
        bindAddress: InetAddress? = null,
        onRefused: (IOException) -> Unit = {},
    ): TlsListener {
        val server = context(trust).serverSocketFactory
            .createServerSocket(port, BACKLOG, bindAddress) as SSLServerSocket
        try {
            TlsSettings.apply(server)
            return TlsListener(server, trust, onRefused)
        } catch (e: Throwable) {
            closeQuietly(server)
            throw e
        }
    }

    /** Accepts devices on one port until [close]. */
    inner class TlsListener internal constructor(
        private val server: SSLServerSocket,
        private val trust: PeerTrust,
        private val onRefused: (IOException) -> Unit,
    ) : Closeable {
        /** The port it listens on. */
        val port: Int get() = server.localPort

        /**
         * Waits for the next device that is accepted, and returns its connection. Refused ones are
         * closed and skipped. A slow handshake holds up the next one for at most
         * [TransportTimeouts.handshakeMillis]. Throws [SocketException] once [close] is called.
         */
        fun accept(): FrameConnection {
            while (true) {
                val socket = server.accept() as SSLSocket
                try {
                    return admit(socket)
                } catch (e: IOException) {
                    closeQuietly(socket)
                    onRefused(e)
                } catch (e: Throwable) {
                    closeQuietly(socket)
                    throw e
                }
            }
        }

        private fun admit(socket: SSLSocket): FrameConnection {
            LocalAddresses.requireLocal(socket.inetAddress)
            socket.needClientAuth = true
            socket.soTimeout = timeouts.handshakeMillis
            socket.startHandshake()
            val connection = FrameConnection(socket, verifiedPeer(socket, trust), timeouts, maxFrameBytes, json)
            connection.sendAccepted()
            socket.soTimeout = timeouts.readMillis
            return connection
        }

        override fun close() = closeQuietly(server)
    }

    private fun context(trust: PeerTrust): SSLContext {
        val context = SSLContext.getInstance(PROTOCOL)
        context.init(arrayOf(DeviceKeyManager(key())), arrayOf(PinningTrustManager(trust)), SecureRandom())
        return context
    }

    /** The peer's fingerprint after the handshake, checked again in case the session was resumed. */
    private fun verifiedPeer(socket: SSLSocket, trust: PeerTrust): String {
        val certificate = socket.session.peerCertificates.firstOrNull()
            ?: throw SSLPeerUnverifiedException("No peer certificate")
        val fingerprint = Fingerprints.of(certificate.encoded)
        if (!trust.accepts(fingerprint)) throw SSLPeerUnverifiedException("The peer certificate is not pinned")
        return fingerprint
    }

    private fun closeQuietly(closeable: Closeable) {
        try {
            closeable.close()
        } catch (e: IOException) {
            // Nothing more to do with it.
        }
    }

    companion object {
        /** Frames larger than this are refused, sent or received (8 MiB). */
        const val DEFAULT_MAX_FRAME_BYTES = 8 * 1024 * 1024

        /** Unknown fields are skipped, so a newer phone may add some. */
        val DEFAULT_JSON: Json = Json { ignoreUnknownKeys = true }

        private const val PROTOCOL = "TLS"
        private const val BACKLOG = 8
    }
}
