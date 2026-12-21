package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.merge.sync
import io.github.kebasaa.littlewardrobes.data.sync.identity.SelfSignedCertificate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Two phones pair over TLS on the loopback address, each with its own key and database (work_plan.md WP-9.2):
 * a correct code stores both sides; a wrong secret, an expired window and a wrong fingerprint store nothing.
 * Under Robolectric for Room; its TLS is Conscrypt, as on a phone.
 */
@RunWith(RobolectricTestRunner::class)
class PairingTest {
    @get:Rule
    val phones = SyncPhones()

    private fun failed(problem: PairingProblem) = PairingResult.Failed(problem)

    private suspend fun assertNothingStored(inviter: PairingPhone, joiner: PairingPhone) {
        assertNull(inviter.device(joiner.id))
        assertNull(inviter.syncPeer(joiner.id))
        assertNull(joiner.device(inviter.id))
        assertNull(joiner.syncPeer(inviter.id))
        assertTrue(inviter.peers.trusted.first().isEmpty())
        assertTrue(joiner.peers.trusted.first().isEmpty())
    }

    @Test
    fun aCorrectPairingStoresBothSides() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        anna.phone.addChild("child-1", "Mia")
        val pairedAtBen = async(start = CoroutineStart.UNDISPATCHED) { ben.peers.newlyPaired.first() }
        val pairedAtAnna = async(start = CoroutineStart.UNDISPATCHED) { anna.peers.newlyPaired.first() }

        val (hosted, joined) = pair(anna, ben)

        assertEquals(ben.id, (hosted as PairingResult.Paired).device.id)
        assertEquals("Ben's phone", hosted.device.name)
        assertEquals(anna.id, (joined as PairingResult.Paired).device.id)
        assertEquals("Anna's phone", joined.device.name)
        assertEquals(anna.id, pairedAtBen.await())
        assertEquals(ben.id, pairedAtAnna.await())

        for (phone in listOf(anna, ben)) {
            for (device in listOf(anna, ben)) {
                val row = checkNotNull(phone.device(device.id))
                assertEquals(device.name, row.name)
                assertEquals(device.id, row.certificateFingerprint)
                assertNull(row.revokedAt)
            }
        }
        // The same versions of the rows on both phones: nothing to ask about later.
        val tables = anna.phone.tables.devices
        for (id in listOf(anna.id, ben.id)) {
            assertEquals(tables.versionOf(anna.device(id)!!), tables.versionOf(ben.device(id)!!))
        }
        assertEquals(listOf(ben.id), anna.peers.trusted.first().map { it.id })
        assertEquals(listOf(anna.id), ben.peers.trusted.first().map { it.id })
        // A first sync is due; where they listen for it, discovery finds out.
        for ((phone, other) in listOf(anna to ben, ben to anna)) {
            val peer = checkNotNull(phone.syncPeer(other.id))
            assertNull(peer.lastSyncAt)
            assertNull(peer.lastSeenAddress)
        }
        assertEquals(anna.household()?.id, ben.household()?.id)

        sync(anna.phone, ben.phone)

        assertNotNull(ben.phone.child("child-1"))
        assertTrue(anna.phone.conflicts().isEmpty())
        assertTrue(ben.phone.conflicts().isEmpty())
    }

    @Test
    fun aWrongSecretFailsAndClosesTheWindow() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        val invitation = anna.pairing.invite()
        val hosting = async(Dispatchers.IO) { invitation.awaitJoiner() }
        val wrong = invitation.code.secret.copyOf().also { it[0] = (it[0] + 1).toByte() }

        val joined = ben.pairing.join(invitation.code.with(secret = wrong))

        assertEquals(failed(PairingProblem.WRONG_CODE), joined)
        assertEquals(failed(PairingProblem.WRONG_CODE), hosting.await())
        // The code works only once, and not after a wrong one.
        assertEquals(failed(PairingProblem.UNREACHABLE), ben.pairing.join(invitation.code))
        assertNothingStored(anna, ben)
    }

    @Test
    fun anExpiredWindowFails() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")

        val (hosted, joined) = pair(anna, ben, beforeJoin = { anna.now = anna.now.plus(Pairing.WINDOW).plusSeconds(1) })

        assertEquals(failed(PairingProblem.EXPIRED), hosted)
        assertEquals(failed(PairingProblem.EXPIRED), joined)
        assertNothingStored(anna, ben)
    }

    @Test
    fun aWrongFingerprintFails() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        val stranger = SelfSignedCertificate.generate().fingerprint

        val (hosted, joined) = pair(anna, ben, scanned = { it.with(deviceId = stranger) }, inviterWaits = true)

        // Ben's phone does not talk to a phone with another certificate; Anna's phone was still waiting.
        assertEquals(failed(PairingProblem.WRONG_CODE), joined)
        assertEquals(failed(PairingProblem.CANCELLED), hosted)
        assertNothingStored(anna, ben)
    }

    @Test
    fun anAddressWhereNobodyListensIsUnreachable() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        val invitation = anna.pairing.invite()
        invitation.cancel()

        assertEquals(failed(PairingProblem.UNREACHABLE), ben.pairing.join(invitation.code))
        assertEquals(failed(PairingProblem.CANCELLED), invitation.awaitJoiner())
    }

    @Test
    fun theCodeOfThisPhoneItselfIsNotJoined() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val invitation = anna.pairing.invite()
        try {
            assertEquals(failed(PairingProblem.SAME_DEVICE), anna.pairing.join(invitation.code))
        } finally {
            invitation.cancel()
        }
    }

    @Test
    fun aJoiningPhoneKeepsItsRecordsAndTakesTheHousehold() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        anna.phone.addChild("child-1", "Mia")
        ben.phone.addChild("child-2", "Leo")
        val bensHousehold = ben.household()!!.id
        val invitation = anna.pairing.invite()
        assertTrue(ben.pairing.needsConfirmation(invitation.code))
        assertFalse(anna.pairing.needsConfirmation(invitation.code))
        invitation.cancel()

        val (hosted, joined) = pair(anna, ben)

        assertTrue(hosted is PairingResult.Paired)
        assertTrue(joined is PairingResult.Paired)
        assertEquals(anna.household()!!.id, ben.household()!!.id)
        assertNotNull(ben.phone.db.householdDao().findById(bensHousehold)?.sync?.deletedAt)
        assertNotNull(ben.phone.child("child-2"))

        // The first sync brings what each phone had to the other one.
        sync(anna.phone, ben.phone)

        for (phone in listOf(anna, ben)) {
            assertNotNull(phone.phone.child("child-1"))
            assertNotNull(phone.phone.child("child-2"))
            assertTrue(phone.phone.conflicts().isEmpty())
            assertEquals(anna.household()!!.id, phone.household()!!.id)
        }
    }

    @Test
    fun aRemovedPhoneCanBePairedAgain() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        pair(anna, ben)
        assertTrue(anna.peers.revoke(ben.id))
        assertTrue(anna.peers.trusted.first().isEmpty())
        assertNotNull(anna.device(ben.id)?.revokedAt)
        anna.now = anna.now.plusSeconds(60)

        val (hosted, joined) = pair(anna, ben)

        assertTrue(hosted is PairingResult.Paired)
        assertTrue(joined is PairingResult.Paired)
        assertNull(anna.device(ben.id)?.revokedAt)
        assertEquals(anna.now, anna.device(ben.id)?.pairedAt)
        assertEquals(listOf(ben.id), anna.peers.trusted.first().map { it.id })

        // Ben's phone hears of both changes, and keeps trusting Anna's.
        sync(anna.phone, ben.phone)
        assertNull(ben.device(ben.id)?.revokedAt)
        assertEquals(listOf(anna.id), ben.peers.trusted.first().map { it.id })
        assertTrue(ben.phone.conflicts().isEmpty())
    }

    @Test
    fun theProofDependsOnTheSecretTheNonceAndTheJoiner() {
        val secret = ByteArray(PairingCode.SECRET_BYTES) { it.toByte() }
        val nonce = ByteArray(PairingProof.NONCE_BYTES) { (it * 3).toByte() }
        val joiner = SelfSignedCertificate.generate().fingerprint
        val proof = PairingProof.of(secret, nonce, joiner)

        assertEquals(32, proof.size)
        assertTrue(PairingProof.matches(proof, PairingProof.of(secret, nonce, joiner)))
        assertFalse(PairingProof.matches(proof, PairingProof.of(secret.copyOf().also { it[3] = 9 }, nonce, joiner)))
        assertFalse(PairingProof.matches(proof, PairingProof.of(secret, nonce.copyOf().also { it[0] = 1 }, joiner)))
        val other = SelfSignedCertificate.generate().fingerprint
        assertFalse(PairingProof.matches(proof, PairingProof.of(secret, nonce, other)))
        assertFalse(PairingProof.matches(proof, null))
        assertTrue(PairingProof.matches(proof, PairingProof.decode(PairingProof.encode(proof))))
    }
}
