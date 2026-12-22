package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.db.DatabaseSyncStore
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.db.HouseholdEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceKey
import io.github.kebasaa.littlewardrobes.data.sync.identity.SelfSignedCertificate
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import io.github.kebasaa.littlewardrobes.data.sync.transport.TransportTimeouts
import java.net.InetAddress
import java.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * A phone that can pair: its own key (its device ID is the key's fingerprint), a database in memory ([SyncPhone])
 * and its [Pairing], reached at the loopback address.
 */
class PairingPhone(val key: DeviceKey, val phone: SyncPhone, val name: String) {
    val id: String = key.fingerprint

    /** The time of [peers] and [pairing]. */
    @Volatile
    var now: Instant = Instant.parse("2026-12-21T10:00:00Z")

    val peers = PeerRepository(
        database = phone.db,
        tables = phone.tables,
        writer = phone.writer,
        syncStore = DatabaseSyncStore(phone.db, phone.clock),
        merge = phone.merge,
        localDeviceId = { id },
        now = { now },
    )

    val pairing = Pairing(
        transport = TlsTransport({ key }, TIMEOUTS),
        peers = peers,
        deviceId = { id },
        deviceName = { name },
        lanAddresses = LanAddressSource { listOf(LOOPBACK) },
        clock = { now },
    )

    /** Also a removed one. */
    suspend fun device(id: String): DeviceEntity? = phone.db.deviceDao().findById(id)

    suspend fun household(): HouseholdEntity? = phone.db.householdDao().findCurrent()

    suspend fun syncPeer(id: String): SyncPeerEntity? = phone.db.syncPeerDao().findById(id)

    companion object {
        val LOOPBACK: InetAddress = InetAddress.getByName("127.0.0.1")
        val TIMEOUTS = TransportTimeouts(connectMillis = 5_000, handshakeMillis = 5_000, readMillis = 5_000)
    }
}

/** A new [PairingPhone] with a key of its own. */
fun SyncPhones.pairingPhone(name: String): PairingPhone {
    val key = SelfSignedCertificate.generate()
    return PairingPhone(key, add(key.fingerprint), name)
}

/**
 * [joiner] scans the code of [inviter], as [scanned] changes it. Returns what each of them saw, the inviting phone
 * first.
 *
 * @param beforeJoin runs once the code is shown.
 * @param inviterWaits the inviting phone goes on waiting after the attempt: its window is closed then.
 * @param role what the invitation lets the joining phone do.
 */
suspend fun pair(
    inviter: PairingPhone,
    joiner: PairingPhone,
    scanned: (PairingCode) -> PairingCode = { it },
    beforeJoin: () -> Unit = {},
    inviterWaits: Boolean = false,
    role: DeviceRole = DeviceRole.FULL,
): Pair<PairingResult, PairingResult> = coroutineScope {
    val invitation = inviter.pairing.invite(role)
    // Undispatched: the window's timer has read the clock before [beforeJoin] can change it.
    val hosting = async(Dispatchers.IO, CoroutineStart.UNDISPATCHED) { invitation.awaitJoiner() }
    beforeJoin()
    val joined = joiner.pairing.join(scanned(invitation.code))
    if (inviterWaits) invitation.cancel()
    hosting.await() to joined
}

/** [code] with another of its parts. */
fun PairingCode.with(
    deviceId: String = this.deviceId,
    secret: ByteArray = this.secret,
    addresses: List<InetAddress> = this.addresses,
    role: DeviceRole = this.role,
): PairingCode = PairingCode(version, householdId, deviceId, addresses, port, secret, role)
