package io.github.kebasaa.littlewardrobes.data.sync.peers

import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.identity.SelfSignedCertificate
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pairingPhone
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The household's list of phones: renaming, removing, and what pairing stores (work_plan.md WP-9.2). */
@RunWith(RobolectricTestRunner::class)
class PeerRepositoryTest {
    @get:Rule
    val phones = SyncPhones()

    /** A phone of the household that [phone] knows of, as if a sync had brought its row. */
    private suspend fun addOther(phone: PairingPhone, name: String): String {
        val id = SelfSignedCertificate.generate().fingerprint
        phone.phone.writer.add(phone.phone.tables.devices, DeviceEntity(id, name, id, phone.now))
        return id
    }

    @Test
    fun thisPhoneIsNamedAndNeverInTheTrustedList() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        assertNull(anna.peers.thisDevice.first())

        assertFalse(anna.peers.renameThisDevice("   "))
        assertNull(anna.peers.thisDevice.first())
        assertTrue(anna.peers.renameThisDevice("  Kitchen tablet  "))

        val self = checkNotNull(anna.peers.thisDevice.first())
        assertEquals(anna.id, self.id)
        assertEquals("Kitchen tablet", self.name)
        assertEquals(anna.id, self.fingerprint)
        assertTrue(anna.peers.trusted.first().isEmpty())
        assertFalse(anna.peers.revoke(anna.id))
    }

    @Test
    fun aPhoneIsRenamed() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = addOther(anna, "Pixel")

        assertTrue(anna.peers.rename(ben, " Ben's Pixel "))
        assertFalse(anna.peers.rename(ben, ""))
        assertFalse(anna.peers.rename("unknown", "Phone"))
        assertTrue(anna.peers.rename(ben, "x".repeat(100)))

        assertEquals("x".repeat(PeerRepository.MAX_NAME_LENGTH), anna.peers.find(ben)?.name)
        assertEquals(listOf(ben), anna.peers.trusted.first().map { it.id })
    }

    @Test
    fun aRemovedPhoneStaysKnownButIsNotTrusted() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = addOther(anna, "Ben's phone")
        val carla = addOther(anna, "Carla's phone")
        anna.now = Instant.parse("2026-12-22T08:00:00Z")

        assertTrue(anna.peers.revoke(ben))
        assertFalse(anna.peers.revoke(ben))
        assertFalse(anna.peers.revoke("unknown"))

        assertEquals(listOf(carla), anna.peers.trusted.first().map { it.id })
        val removed = checkNotNull(anna.peers.find(ben))
        assertEquals(anna.now, removed.revokedAt)
        // Removing never deletes the row.
        assertNull(anna.device(ben)?.sync?.deletedAt)
    }

    @Test
    fun pairingKeepsWhatThisPhoneKnowsOfTheOther() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        val lastSync = Instant.parse("2026-12-01T12:00:00Z")
        // Written by discovery and sync.
        val known = SyncPeerEntity(ben.id, lastSeenAddress = "10.0.0.2:41000", lastSyncAt = lastSync)
        anna.phone.db.syncPeerDao().save(known)

        val paired = anna.peers.acceptPeer(ben.peers.joinerRows(ben.name), ben.id)

        assertEquals(known, anna.syncPeer(ben.id))
        assertEquals(PairedDevice(ben.id, "Ben's phone", ben.id, ben.now), paired)
        assertEquals(listOf(paired), anna.peers.trusted.first())
    }

    @Test
    fun onlyTheRowOfThePairedPhoneIsAccepted() = runBlocking {
        val anna = phones.pairingPhone("Anna's phone")
        val ben = phones.pairingPhone("Ben's phone")
        val rows = ben.peers.joinerRows(ben.name)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { anna.peers.acceptPeer(rows, SelfSignedCertificate.generate().fingerprint) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { anna.peers.acceptPeer(rows + rows, ben.id) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { anna.peers.acceptPeer(anna.peers.joinerRows(anna.name), anna.id) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { anna.peers.joinHousehold(rows, ben.peers.householdId(), ben.id) }
        }
        assertNull(anna.device(ben.id))
        assertNull(anna.syncPeer(ben.id))
        assertTrue(anna.peers.trusted.first().isEmpty())
    }
}
