package io.github.kebasaa.littlewardrobes.data.sync.transport

import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceKey
import io.github.kebasaa.littlewardrobes.data.sync.identity.SelfSignedCertificate
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Two in-process devices with pinned test certificates over loopback (work_plan.md WP-9.1).
 * Runs on the JVM's TLS (JSSE); [TlsTransportRobolectricTest] runs the same under Robolectric,
 * whose TLS is Conscrypt as on a phone.
 */
open class TlsTransportTest {
    private val loopback: InetAddress = InetAddress.getLoopbackAddress()
    private val phoneA: DeviceKey = SelfSignedCertificate.generate()
    private val phoneB: DeviceKey = SelfSignedCertificate.generate()
    private val stranger: DeviceKey = SelfSignedCertificate.generate()

    private val timeouts = TransportTimeouts(connectMillis = 5_000, handshakeMillis = 5_000, readMillis = 5_000)
    private val executor: ExecutorService = Executors.newCachedThreadPool()
    private val toClose = mutableListOf<Closeable>()

    @After
    fun closeAll() {
        toClose.forEach { it.close() }
        executor.shutdownNow()
    }

    @Serializable
    data class Note(val text: String, val count: Int)

    private fun transport(
        key: DeviceKey,
        timeouts: TransportTimeouts = this.timeouts,
        maxFrameBytes: Int = TlsTransport.DEFAULT_MAX_FRAME_BYTES,
    ) = TlsTransport({ key }, timeouts, maxFrameBytes)

    private fun <T : Closeable> T.opened(): T = also { toClose += it }

    private fun <T> background(block: () -> T): Future<T> = executor.submit(Callable { block() })

    private fun <T> Future<T>.await(): T = get(WAIT_SECONDS, TimeUnit.SECONDS)

    /** Phone A listens for phone B; B connects to A. Returns (A's side, B's side). */
    private fun pair(
        listenerTransport: TlsTransport = transport(phoneA),
        clientTransport: TlsTransport = transport(phoneB),
    ): Pair<FrameConnection, FrameConnection> {
        val listener = listenerTransport.listen(PeerTrust.only(phoneB.fingerprint), bindAddress = loopback).opened()
        val accepted = background { listener.accept() }
        val client = clientTransport.connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).opened()
        return accepted.await().opened() to client
    }

    @Test
    fun twoPinnedDevicesExchangeFrames() {
        val (atA, atB) = pair()

        assertEquals(phoneB.fingerprint, atA.peerFingerprint)
        assertEquals(phoneA.fingerprint, atB.peerFingerprint)

        atB.send(Note.serializer(), Note("Größe 74 – Hosen ✓", 3))
        atB.send(Note.serializer(), Note("second", 4))
        assertEquals(Note("Größe 74 – Hosen ✓", 3), atA.receive(Note.serializer()))
        assertEquals(Note("second", 4), atA.receive(Note.serializer()))

        atA.sendText("""{"text":"answer","count":5,"newField":true}""")
        assertEquals(Note("answer", 5), atB.receive(Note.serializer()))
    }

    @Test
    fun aLargeFrameArrivesWhole() {
        val (atA, atB) = pair()
        val text = "x".repeat(3 * 1024 * 1024)

        val received = background { atA.receiveText() }
        atB.sendText(text)

        assertEquals(text, received.await())
    }

    @Test
    fun anUnpinnedClientIsRefused() {
        val refused = LinkedBlockingQueue<IOException>()
        val listener = transport(phoneA)
            .listen(PeerTrust.only(phoneB.fingerprint), bindAddress = loopback, onRefused = { refused += it })
            .opened()
        val accepted = background { listener.accept() }

        assertThrows(IOException::class.java) {
            transport(stranger).connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).close()
        }
        assertNotNull(refused.poll(WAIT_SECONDS, TimeUnit.SECONDS))

        // The listener goes on, and the paired phone still gets in.
        transport(phoneB).connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).opened()
        assertEquals(phoneB.fingerprint, accepted.await().opened().peerFingerprint)
    }

    @Test
    fun anUnpinnedListenerIsRefused() {
        val listener = transport(stranger).listen(PeerTrust.only(phoneB.fingerprint), bindAddress = loopback).opened()
        background { listener.accept() }

        assertThrows(IOException::class.java) {
            transport(phoneB).connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).close()
        }
    }

    /** The trust is asked at each connection: a device removed from the household is refused. */
    @Test
    fun aRevokedDeviceIsRefused() {
        val paired = mutableSetOf(phoneB.fingerprint)
        val listener = transport(phoneA)
            .listen(PeerTrust { synchronized(paired) { it in paired } }, bindAddress = loopback)
            .opened()
        val first = background { listener.accept() }
        transport(phoneB).connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).opened()
        first.await().opened()

        synchronized(paired) { paired.clear() }
        background { listener.accept() }
        assertThrows(IOException::class.java) {
            transport(phoneB).connect(loopback, listener.port, PeerTrust.only(phoneA.fingerprint)).close()
        }
    }

    @Test
    fun aNonLocalAddressIsRefusedBeforeConnecting() {
        listOf("8.8.8.8", "100.64.0.1", "2001:db8::1").forEach { address ->
            assertThrows(address, NonLocalAddressException::class.java) {
                transport(phoneB).connect(InetAddress.getByName(address), 443, PeerTrust.only(phoneA.fingerprint))
            }
        }
    }

    @Test
    fun aFrameOverTheLimitIsNotSent() {
        val (_, atB) = pair(clientTransport = transport(phoneB, maxFrameBytes = 1024))

        assertThrows(FrameException::class.java) { atB.sendText("y".repeat(2000)) }
    }

    @Test
    fun aFrameOverTheLimitIsNotReceived() {
        val (atA, atB) = pair(listenerTransport = transport(phoneA, maxFrameBytes = 1024))

        atB.sendText("y".repeat(2000))
        assertThrows(FrameException::class.java) { atA.receiveText() }
    }

    @Test
    fun aFrameThatIsNotTheMessageIsAFrameError() {
        val (atA, atB) = pair()

        atB.sendText("not json")
        assertThrows(FrameException::class.java) { atA.receive(Note.serializer()) }
    }

    @Test
    fun aSilentPeerTimesOut() {
        val (_, atB) = pair(clientTransport = transport(phoneB, timeouts.copy(readMillis = 300)))

        assertThrows(SocketTimeoutException::class.java) { atB.receiveText() }
    }

    @Test
    fun aClosedConnectionEndsTheRead() {
        val (atA, atB) = pair()

        atA.close()
        assertThrows(IOException::class.java) { atB.receiveText() }
    }

    private companion object {
        const val WAIT_SECONDS = 20L
    }
}
