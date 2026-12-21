package io.github.kebasaa.littlewardrobes.data.sync.transport

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.charset.CharacterCodingException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

/**
 * A TLS connection to another device of the household, carrying JSON messages as frames: a 4-byte
 * big-endian length, then that many bytes of UTF-8 (work_plan.md B8 "Transport"). Made by
 * [TlsTransport]: both sides are authenticated and pinned when it exists.
 *
 * Blocking; use it from a background thread. One thread may send while another receives.
 * Any [IOException] means the connection is broken: close it.
 */
class FrameConnection internal constructor(
    private val socket: SSLSocket,
    /** The fingerprint of the other device's certificate, its device ID. */
    val peerFingerprint: String,
    private val timeouts: TransportTimeouts,
    private val maxFrameBytes: Int,
    private val json: Json,
) : Closeable {
    private val input = DataInputStream(BufferedInputStream(socket.inputStream))
    private val output = DataOutputStream(BufferedOutputStream(socket.outputStream))
    private val readLock = Any()
    private val writeLock = Any()

    /** Where the other device is. */
    val peerAddress: InetAddress get() = socket.inetAddress

    /** Sends [value] as one frame. */
    fun <T> send(serializer: SerializationStrategy<T>, value: T) = sendText(json.encodeToString(serializer, value))

    /**
     * Waits for the next frame and reads it as [deserializer]. A frame that is not that is a
     * [FrameException].
     */
    fun <T> receive(deserializer: DeserializationStrategy<T>): T {
        val text = receiveText()
        return try {
            json.decodeFromString(deserializer, text)
        } catch (e: SerializationException) {
            throw FrameException("The frame is not the expected message", e)
        } catch (e: IllegalArgumentException) {
            throw FrameException("The frame is not the expected message", e)
        }
    }

    /** Sends [text] (JSON) as one frame. */
    fun sendText(text: String) {
        val bytes = text.encodeToByteArray()
        if (bytes.isEmpty()) throw FrameException("An empty frame is not a message")
        writeFrame(bytes)
    }

    /** Waits for the next frame, as text. */
    fun receiveText(): String {
        val bytes = readFrame()
        if (bytes.isEmpty()) throw FrameException("An empty frame is not a message")
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) {
            throw FrameException("The frame is not UTF-8", e)
        }
    }

    override fun close() {
        try {
            socket.close()
        } catch (e: IOException) {
            // Closed already, or the other side has gone: nothing to do.
        }
    }

    /** The listener's answer to a good handshake: an empty frame (see [TlsTransport]). */
    internal fun sendAccepted() = writeFrame(ByteArray(0))

    /** Waits for [sendAccepted]: with TLS 1.3 a refused client learns of it only here. */
    internal fun awaitAccepted() {
        if (readFrame().isNotEmpty()) throw FrameException("The listener did not accept the connection")
    }

    private fun writeFrame(bytes: ByteArray) {
        if (bytes.size > maxFrameBytes) throw FrameException("The frame is too large")
        synchronized(writeLock) {
            withWriteDeadline {
                output.writeInt(bytes.size)
                output.write(bytes)
                output.flush()
            }
        }
    }

    private fun readFrame(): ByteArray = synchronized(readLock) {
        val length = input.readInt()
        if (length < 0 || length > maxFrameBytes) throw FrameException("The frame is too large")
        val bytes = ByteArray(length)
        input.readFully(bytes)
        bytes
    }

    /** Sockets have no write timeout: past [TransportTimeouts.writeMillis], close the socket. */
    private fun withWriteDeadline(write: () -> Unit) {
        val expired = AtomicBoolean(false)
        val deadline = deadlines.schedule(
            Runnable {
                expired.set(true)
                close()
            },
            timeouts.writeMillis,
            TimeUnit.MILLISECONDS,
        )
        try {
            write()
        } catch (e: IOException) {
            if (expired.get()) throw SocketTimeoutException("Sending a frame took too long")
            throw e
        } finally {
            deadline.cancel(false)
        }
    }

    private companion object {
        /** One daemon thread for the write deadlines of all connections. */
        val deadlines: ScheduledThreadPoolExecutor by lazy {
            ScheduledThreadPoolExecutor(
                1,
                ThreadFactory { runnable -> Thread(runnable, "sync-write-deadline").apply { isDaemon = true } },
            ).apply { removeOnCancelPolicy = true }
        }
    }
}

/** A frame that breaks the rules: too large, empty, not UTF-8, or not the expected message. */
class FrameException(message: String, cause: Throwable? = null) : IOException(message, cause)
