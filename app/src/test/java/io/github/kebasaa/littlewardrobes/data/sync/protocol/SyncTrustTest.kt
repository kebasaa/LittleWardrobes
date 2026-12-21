package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.merge.SentRow
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pair
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Which phones a phone syncs with comes from the synced `Device` rows (work_plan.md B8 "Trust"). A phone that was
 * removed can still sync with one that has not heard of it yet; what it sends there must not make it trusted again,
 * and must not take the household away.
 */
@RunWith(RobolectricTestRunner::class)
class SyncTrustTest {
    private val phones = SyncPhones()
    private val devices = SyncDevices(phones)

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(phones).around(devices)

    /** Anna's phone has paired Ben's and Carl's, and both have heard of each other. */
    private suspend fun household(): Triple<SyncDevice, SyncDevice, SyncDevice> {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        val carl = devices.add("Carl's phone")
        pair(anna.pairing, ben.pairing)
        pair(anna.pairing, carl.pairing)
        send(anna, ben)
        send(anna, carl)
        assertEquals(setOf(anna.id, carl.id), trusted(ben))
        assertEquals(setOf(anna.id, ben.id), trusted(carl))
        return Triple(anna, ben, carl)
    }

    /** All changes of [from] that [to] does not have, taken as in a sync between them. */
    private suspend fun send(from: SyncDevice, to: SyncDevice) {
        to.data.take(from.id, from.data.changesFor(to.id, after = 0, limit = 100_000))
    }

    /** [rows] as [from] would send them in a sync with [to]. */
    private suspend fun sendRows(from: SyncDevice, to: SyncDevice, vararg rows: SentRow) {
        to.data.take(from.id, ChangeBatch(rows.toList(), erased = emptyList(), lastSeq = 1, isLast = true))
    }

    private suspend fun trusted(device: SyncDevice): Set<String> =
        device.pairing.peers.trusted.first().map { it.id }.toSet()

    private suspend fun deviceRow(device: SyncDevice, id: String): RowVersion =
        checkNotNull(device.phone.tables.devices.findVersion(id))

    /** A change by [deviceId] a day after everything else: later than any phone's. */
    private fun farLater(deviceId: String) =
        Hlc(wallMillis = System.currentTimeMillis() + 86_400_000L, counter = 0, deviceId = deviceId)

    @Test
    fun aRemovedPhoneDoesNotMakeItselfTrustedAgainThroughAPhoneThatHasNotHeardOfIt() = runBlocking {
        val (anna, ben, carl) = household()
        val firstPaired = checkNotNull(carl.pairing.device(ben.id)).pairedAt
        anna.pairing.now = anna.pairing.now.plusSeconds(60)
        assertTrue(anna.pairing.peers.revoke(ben.id))

        // Ben's phone says of itself, with a later change, that it is paired, also since much later; and claims to
        // have seen every change of Anna's phone.
        phones.later(ben.phone)
        ben.phone.writer.update(ben.phone.tables.devices, ben.id) {
            it.copy(name = "Ben's other name", revokedAt = null, pairedAt = anna.pairing.now.plusSeconds(3_600))
        }
        val forged = deviceRow(ben, ben.id).copy(updatedAt = farLater(anna.id))
        send(ben, carl)
        sendRows(ben, carl, SentRow(Tables.DEVICE, forged, emptySet()))

        // Carl's phone has not heard of the removal yet, so it still trusts Ben's. It takes the name, not the rest.
        assertEquals(setOf(anna.id, ben.id), trusted(carl))
        assertEquals("Ben's other name", carl.pairing.device(ben.id)?.name)
        assertEquals(firstPaired, carl.pairing.device(ben.id)?.pairedAt)

        // Once Carl's and Anna's phones have synced, neither trusts Ben's phone.
        send(carl, anna)
        send(anna, carl)
        assertEquals(setOf(carl.id), trusted(anna))
        assertEquals(setOf(anna.id), trusted(carl))
        assertEquals(anna.pairing.now, carl.pairing.device(ben.id)?.revokedAt)
        assertTrue(anna.phone.conflicts().none { it.tableName == Tables.DEVICE && it.field != "name" })

        // Paired again on Anna's phone, it is trusted again everywhere: the pairing is later than the removal.
        anna.pairing.now = anna.pairing.now.plusSeconds(60)
        pair(anna.pairing, ben.pairing)
        send(anna, carl)
        assertEquals(setOf(anna.id, ben.id), trusted(carl))
        assertNull(carl.pairing.device(ben.id)?.revokedAt)
    }

    @Test
    fun aDeviceRowIsThePhoneWithThatCertificate() = runBlocking {
        val (anna, ben, carl) = household()
        val annas = deviceRow(ben, anna.id)

        // Another certificate for Anna's phone, and a phone whose ID is not its certificate.
        val otherCertificate = annas.copy(
            updatedAt = farLater(ben.id),
            fields = annas.fields + ("certificateFingerprint" to JsonPrimitive(ben.id)),
        )
        val stranger = annas.copy(id = "a-phone-that-is-not-its-certificate")
        sendRows(
            ben,
            carl,
            SentRow(Tables.DEVICE, otherCertificate, emptySet()),
            SentRow(Tables.DEVICE, stranger, emptySet()),
        )

        assertEquals(anna.id, carl.pairing.device(anna.id)?.certificateFingerprint)
        assertNull(carl.pairing.device(stranger.id))
        assertEquals(setOf(anna.id, ben.id), trusted(carl))
    }

    @Test
    fun aSyncDoesNotTakeTheHouseholdAway() = runBlocking {
        val (anna, ben, carl) = household()
        val household = checkNotNull(carl.pairing.household())
        val ours = checkNotNull(ben.phone.tables.households.findVersion(household.id))

        // An older household, and the removal of this one.
        val older = ours.copy(id = "an-older-household", createdAt = Hlc(1, counter = 0, deviceId = ben.id))
        val removal = farLater(ben.id)
        val removed = ours.copy(
            updatedAt = removal,
            deletedAt = removal,
            clocks = ours.clocks + ("deletedAt" to removal),
        )
        sendRows(
            ben,
            carl,
            SentRow(Tables.HOUSEHOLD, older, emptySet()),
            SentRow(Tables.HOUSEHOLD, removed, emptySet()),
        )

        assertEquals(household.id, carl.pairing.household()?.id)
        assertNull(carl.phone.db.householdDao().findById(older.id))
        assertNull(carl.phone.db.householdDao().findById(household.id)?.sync?.deletedAt)
        assertEquals(household.id, carl.data.householdId())
        // A name given on another phone still comes through.
        anna.phone.writer.update(anna.phone.tables.households, household.id) { it.copy(name = "The Garcias") }
        send(anna, carl)
        assertEquals("The Garcias", carl.pairing.household()?.name)
    }

    @Test
    fun aPhoneThatJoinsAnotherHouseholdLeavesItsOtherPhonesBehind() = runBlocking {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        val dora = devices.add("Dora's phone")
        // Ben's and Dora's phones were a household of their own.
        pair(ben.pairing, dora.pairing)
        assertEquals(setOf(dora.id), trusted(ben))

        pair(anna.pairing, ben.pairing)

        assertEquals(setOf(anna.id), trusted(ben))
        val left = checkNotNull(ben.pairing.device(dora.id))
        assertNotNull(left.revokedAt)
        assertNotNull(left.sync.deletedAt)
        // Its row reaches Anna's phone as a phone that is not paired, and not in the list.
        send(ben, anna)
        assertEquals(setOf(ben.id), trusted(anna))
        assertNotNull(anna.pairing.device(dora.id)?.revokedAt)
        assertNull(anna.pairing.peers.find(dora.id))
    }
}
