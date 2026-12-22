package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.transport.FrameConnection
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerTrust
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import java.io.Closeable
import java.io.IOException
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/**
 * Pairing with a QR code (SYNC-04, SYNC-05; work_plan.md B8 "Pairing"). One phone [invite]s and shows the code of
 * its [Invitation]; the other one scans it and [join]s. The code only says how to reach the inviting phone, which
 * certificate it has, and a one-time secret; no data of the household.
 *
 * 1. The inviting phone opens a TLS listener for five minutes ([WINDOW]). It accepts any certificate, since the
 *    joining phone is not known yet; the proof below decides.
 * 2. The joining phone connects and accepts only the certificate whose fingerprint is in the code.
 * 3. It proves that it scanned the code: `HMAC-SHA256(secret, nonce ‖ its fingerprint)` ([PairingProof]), the
 *    nonce new from the inviting phone. A wrong proof closes the window.
 * 4. Both phones store each other ([PeerRepository]); the joining one takes the household of the inviting one.
 *    The first sync then brings everything else, also what the joining phone had (WP-9.4).
 * 5. The inviting phone gives the joining one the role of the invitation (SYNC-15): it writes it into its row of
 *    that phone and hands the row back. What the joining phone says of its own role counts nowhere.
 *
 * The secret is never sent and never stored; it is gone with the [Invitation].
 *
 * @param deviceId this phone's device ID, the fingerprint of the certificate that [transport] presents.
 * @param deviceName the name this phone has in the household's list until someone renames it.
 */
class Pairing(
    private val transport: TlsTransport,
    private val peers: PeerRepository,
    private val deviceId: () -> String,
    private val deviceName: () -> String,
    lanAddresses: LanAddressSource,
    private val clock: () -> Instant = Instant::now,
    private val random: SecureRandom = SecureRandom(),
    private val window: Duration = WINDOW,
) {
    /** Where this phone can be reached in the home network. Tests replace it. */
    @Volatile
    internal var lanAddresses: LanAddressSource = lanAddresses

    /**
     * Opens a pairing window for a phone with [role] and makes its code. Throws [NoLocalNetworkException] if this
     * phone is not in a Wi-Fi network, [ViewingOnlyException] if it has viewing only itself, any other [IOException]
     * if it cannot listen. Wait for the other phone with [Invitation.awaitJoiner].
     */
    suspend fun invite(role: DeviceRole = DeviceRole.FULL): Invitation = withContext(Dispatchers.IO) {
        if (peers.isViewer()) throw ViewingOnlyException()
        val addresses = lanAddresses.addresses()
        if (addresses.isEmpty()) throw NoLocalNetworkException()
        val householdId = peers.householdId()
        val listener = transport.listen(PeerTrust { true })
        val secret = ByteArray(PairingCode.SECRET_BYTES).also { random.nextBytes(it) }
        val code = PairingCode(PairingCode.VERSION, householdId, deviceId(), addresses, listener.port, secret, role)
        Invitation(code, clock().plus(window), listener)
    }

    /**
     * Whether joining the household of [code] should be confirmed first: this phone has records of its own, in a
     * household of its own. They are kept and shared with the household.
     */
    suspend fun needsConfirmation(code: PairingCode): Boolean =
        withContext(Dispatchers.IO) { peers.isInOtherHousehold(code.householdId) }

    /**
     * Why this phone may not join the household of [code], null if it may (SYNC-15). It always may if it is in that
     * household already or was before, e.g. a grandparent's phone that was removed or restored from a backup; the role
     * is then the one of the code. Into another household,
     * - a phone with viewing only does not go: the records on it are not its own to share;
     * - one with records of its own does not go to view only: they would stay on it and reach no one.
     */
    suspend fun refusalOf(code: PairingCode): PairingProblem? = when {
        !withContext(Dispatchers.IO) { peers.isInOtherHousehold(code.householdId) } -> null
        peers.isViewer() -> PairingProblem.VIEWER_OF_OTHER_HOUSEHOLD
        code.role == DeviceRole.VIEWER && peers.hasOwnRecords() -> PairingProblem.VIEWER_HAS_RECORDS
        else -> null
    }

    /** Joins the household of the phone that shows [code]. Cancelling the coroutine stops it. */
    suspend fun join(code: PairingCode): PairingResult {
        val refusal = refusalOf(code)
        val closer = Closer()
        return try {
            closing(closer) {
                when {
                    code.version != PairingCode.VERSION -> PairingResult.Failed(PairingProblem.VERSION)
                    code.deviceId == deviceId() -> PairingResult.Failed(PairingProblem.SAME_DEVICE)
                    refusal != null -> PairingResult.Failed(refusal)
                    else -> try {
                        joinWith(code, closer)
                    } catch (e: Failure) {
                        PairingResult.Failed(e.problem)
                    }
                }
            }
        } finally {
            closer.close()
        }
    }

    private suspend fun joinWith(code: PairingCode, closer: Closer): PairingResult {
        val connection = connect(code, closer)
        try {
            val challenge = expect<PairingMessage.Challenge>(connection)
            if (challenge.version != PairingCode.VERSION) throw Failure(PairingProblem.VERSION)
            val nonce = PairingProof.decode(challenge.nonce)?.takeIf { it.size == PairingProof.NONCE_BYTES }
                ?: throw Failure(PairingProblem.INTERRUPTED)
            val proof = PairingProof.of(code.secret, nonce, deviceId())
            connection.send(PairingMessage.serializer(), PairingMessage.Proof(PairingProof.encode(proof)))
            val welcome = expect<PairingMessage.Welcome>(connection)
            val device = peers.joinHousehold(welcome.rows, householdId = code.householdId, deviceId = code.deviceId)
            connection.send(PairingMessage.serializer(), PairingMessage.Joined(peers.joinerRows(deviceName())))
            val finished = expect<PairingMessage.Finished>(connection)
            peers.takeOwnRow(finished.rows)
            peers.notifyPaired(device.id)
            return PairingResult.Paired(device)
        } catch (e: IOException) {
            return PairingResult.Failed(PairingProblem.INTERRUPTED)
        } catch (e: SerializationException) {
            return PairingResult.Failed(PairingProblem.INTERRUPTED)
        } catch (e: IllegalArgumentException) {
            return PairingResult.Failed(PairingProblem.INTERRUPTED)
        }
    }

    /** The first of the code's addresses where the phone with the code's certificate answers. */
    private fun connect(code: PairingCode, closer: Closer): FrameConnection {
        var problem = PairingProblem.UNREACHABLE
        for (address in code.addresses) {
            try {
                return closer.register(transport.connect(address, code.port, PeerTrust.only(code.deviceId)))
            } catch (e: SSLException) {
                // A phone answers there, but not the one that showed the code.
                problem = PairingProblem.WRONG_CODE
            } catch (e: IOException) {
                // Not at this address: try the next one.
            }
        }
        throw Failure(problem)
    }

    /** The next message, if it is a [T]. */
    private inline fun <reified T : PairingMessage> expect(connection: FrameConnection): T =
        when (val message = connection.receive(PairingMessage.serializer())) {
            is T -> message
            is PairingMessage.Refused -> throw Failure(problemOf(message.reason))
            else -> throw Failure(PairingProblem.INTERRUPTED)
        }

    /**
     * A pairing window: a listener for one joining phone, until [expiresAt]. Show [code] as a QR code, then call
     * [awaitJoiner] once.
     */
    inner class Invitation internal constructor(
        val code: PairingCode,
        val expiresAt: Instant,
        private val listener: TlsTransport.TlsListener,
    ) {
        private val closer = Closer().apply { register(listener) }

        @Volatile
        private var isExpired = false

        /**
         * Waits for a phone to join, and pairs with it. A connection that brings no proof is closed and the next one
         * awaited; after a wrong proof the window is closed. Ends at [expiresAt] at the latest, or when [cancel] is
         * called or the coroutine is cancelled.
         */
        suspend fun awaitJoiner(): PairingResult = coroutineScope {
            val remaining = Duration.between(clock(), expiresAt).toMillis().coerceAtLeast(0)
            val timer = launch {
                delay(remaining)
                isExpired = true
                closer.close()
            }
            try {
                closing(closer) { serve() }
            } finally {
                timer.cancel()
                closer.close()
            }
        }

        /** Closes the window. [awaitJoiner] then ends with [PairingProblem.CANCELLED]. */
        fun cancel() = closer.close()

        private suspend fun serve(): PairingResult {
            while (true) {
                val connection = try {
                    listener.accept()
                } catch (e: IOException) {
                    val problem = if (isExpired || !clock().isBefore(expiresAt)) {
                        PairingProblem.EXPIRED
                    } else {
                        PairingProblem.CANCELLED
                    }
                    return PairingResult.Failed(problem)
                }
                closer.register(connection)
                val result = try {
                    pairWith(connection)
                } finally {
                    connection.close()
                }
                if (result != null) return result
            }
        }

        /** Null if this was no attempt to pair: the window stays open. */
        private suspend fun pairWith(connection: FrameConnection): PairingResult? {
            var isProven = false
            try {
                val nonce = ByteArray(PairingProof.NONCE_BYTES).also { random.nextBytes(it) }
                val challenge = PairingMessage.Challenge(PairingCode.VERSION, PairingProof.encode(nonce))
                connection.send(PairingMessage.serializer(), challenge)
                val proof = connection.receive(PairingMessage.serializer()) as? PairingMessage.Proof ?: return null
                val expected = PairingProof.of(code.secret, nonce, connection.peerFingerprint)
                val refusal = when {
                    !clock().isBefore(expiresAt) -> Refusal.EXPIRED
                    !PairingProof.matches(expected, PairingProof.decode(proof.proof)) -> Refusal.WRONG_CODE
                    else -> null
                }
                if (refusal != null) {
                    refuse(connection, refusal)
                    return PairingResult.Failed(problemOf(refusal))
                }
                isProven = true
                connection.send(PairingMessage.serializer(), PairingMessage.Welcome(peers.inviterRows(deviceName())))
                val joined = connection.receive(PairingMessage.serializer()) as? PairingMessage.Joined
                    ?: return PairingResult.Failed(PairingProblem.INTERRUPTED)
                val device = peers.acceptPeer(joined.rows, deviceId = connection.peerFingerprint, role = code.role)
                finish(connection, device)
                return PairingResult.Paired(device)
            } catch (e: IOException) {
                return if (isProven) PairingResult.Failed(PairingProblem.INTERRUPTED) else null
            } catch (e: SerializationException) {
                return PairingResult.Failed(PairingProblem.INTERRUPTED)
            } catch (e: IllegalArgumentException) {
                return PairingResult.Failed(PairingProblem.INTERRUPTED)
            }
        }

        /** Both are stored here: a lost [PairingMessage.Finished] does not change that. */
        private suspend fun finish(connection: FrameConnection, device: PairedDevice) {
            try {
                connection.send(PairingMessage.serializer(), PairingMessage.Finished(peers.rowsOf(device.id)))
            } catch (e: IOException) {
                // The joining phone has stored this one already; it only does not know that it is done.
            }
            peers.notifyPaired(device.id)
        }

        private fun refuse(connection: FrameConnection, reason: Refusal) {
            try {
                connection.send(PairingMessage.serializer(), PairingMessage.Refused(reason))
            } catch (e: IOException) {
                // It has gone already.
            }
        }

        /** Without the secret. */
        override fun toString(): String = "Invitation($code, until $expiresAt)"
    }

    /** A step that ends the pairing. */
    private class Failure(val problem: PairingProblem) : Exception()

    companion object {
        /** How long an invitation can be used. */
        val WINDOW: Duration = Duration.ofMinutes(5)

        private fun problemOf(reason: Refusal): PairingProblem = when (reason) {
            Refusal.WRONG_CODE -> PairingProblem.WRONG_CODE
            Refusal.EXPIRED -> PairingProblem.EXPIRED
            Refusal.VERSION -> PairingProblem.VERSION
        }

        /**
         * Runs [block] on a background thread, where it may block on the network. If the coroutine is cancelled,
         * [closer] is closed, which ends what blocks.
         */
        private suspend fun <T> closing(closer: Closer, block: suspend () -> T): T = coroutineScope {
            val work = async(Dispatchers.IO) { block() }
            try {
                work.await()
            } catch (e: CancellationException) {
                closer.close()
                throw e
            }
        }
    }
}

/** Closes what was registered, once; what is registered after that is closed at once. */
internal class Closer : Closeable {
    private val items = mutableListOf<Closeable>()
    private var isClosed = false

    fun <T : Closeable> register(item: T): T {
        val closeNow = synchronized(this) {
            if (!isClosed) items += item
            isClosed
        }
        if (closeNow) closeQuietly(item)
        return item
    }

    override fun close() {
        val toClose = synchronized(this) {
            isClosed = true
            items.toList().also { items.clear() }
        }
        toClose.forEach { closeQuietly(it) }
    }

    private fun closeQuietly(item: Closeable) {
        try {
            item.close()
        } catch (e: IOException) {
            // Closed already.
        }
    }
}
