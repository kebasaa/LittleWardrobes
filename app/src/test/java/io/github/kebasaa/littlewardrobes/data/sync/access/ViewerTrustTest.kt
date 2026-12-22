package io.github.kebasaa.littlewardrobes.data.sync.access

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.merge.ErasedRow
import io.github.kebasaa.littlewardrobes.data.merge.SentRow
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingCode
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingProblem
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingResult
import io.github.kebasaa.littlewardrobes.data.sync.pairing.ViewingOnlyException
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pair
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncDevice
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncDevices
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Viewing only (SYNC-15, work_plan.md B8 "Trust"): the inviting phone decides the role, a viewer receives everything
 * and sends nothing but its name, and the phones take nothing else from it, however it tries.
 */
@RunWith(RobolectricTestRunner::class)
class ViewerTrustTest {
    private val phones = SyncPhones()
    private val devices = SyncDevices(phones)

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(phones).around(devices)

    /** Anna's phone has paired Ben's with viewing only and Carl's with full access; all have heard of each other. */
    private suspend fun household(): Triple<SyncDevice, SyncDevice, SyncDevice> {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        val carl = devices.add("Carl's phone")
        anna.phone.addChild("mia", "Mia")
        assertPaired(pair(anna.pairing, ben.pairing, role = DeviceRole.VIEWER))
        assertPaired(pair(anna.pairing, carl.pairing))
        for (other in listOf(ben, carl)) {
            send(anna, other)
            send(other, anna)
        }
        send(anna, ben)
        send(anna, carl)
        return Triple(anna, ben, carl)
    }

    private fun assertPaired(results: Pair<PairingResult, PairingResult>) {
        assertTrue(results.toString(), results.first is PairingResult.Paired && results.second is PairingResult.Paired)
    }

    /** All changes of [from] that [to] does not have, taken as in a sync between them. */
    private suspend fun send(from: SyncDevice, to: SyncDevice) {
        to.data.take(from.id, from.data.changesFor(to.id, after = 0, limit = 100_000))
    }

    /** [rows] as [from] would send them in a sync with [to], with [erased]. */
    private suspend fun sendRows(
        from: SyncDevice,
        to: SyncDevice,
        rows: List<SentRow>,
        erased: List<ErasedRow> = emptyList(),
    ) {
        to.data.take(from.id, ChangeBatch(rows, erased, lastSeq = 1, isLast = true))
    }

    private suspend fun SyncDevice.roleOf(other: SyncDevice): DeviceRole? = pairing.device(other.id)?.role

    private suspend fun trusted(device: SyncDevice): Set<String> =
        device.pairing.peers.trusted.first().map { it.id }.toSet()

    private suspend fun deviceRow(device: SyncDevice, id: String): RowVersion =
        checkNotNull(device.phone.tables.devices.findVersion(id))

    /** A change by [deviceId] a day after everything else: later than any phone's. */
    private fun farLater(deviceId: String) =
        Hlc(wallMillis = System.currentTimeMillis() + 86_400_000L, counter = 0, deviceId = deviceId)

    // The role of the invitation

    @Test
    fun theCodeSaysTheRole() = runBlocking {
        val anna = devices.add("Anna's phone")
        val viewer = anna.pairing.pairing.invite(DeviceRole.VIEWER)
        val full = anna.pairing.pairing.invite(DeviceRole.FULL)
        viewer.cancel()
        full.cancel()

        assertTrue(viewer.code.text().endsWith("&r=viewer"))
        assertFalse(full.code.text().contains("&r="))
        assertEquals(DeviceRole.VIEWER, PairingCode.parse(viewer.code.text())?.role)
        assertEquals(DeviceRole.FULL, PairingCode.parse(full.code.text())?.role)
        assertNull(PairingCode.parse(full.code.text() + "&r=owner"))
    }

    @Test
    fun theInvitingPhoneWritesTheRole() = runBlocking {
        val (anna, ben, carl) = household()

        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
        assertEquals(anna.pairing.now, anna.pairing.device(ben.id)?.roleSetAt)
        assertEquals(DeviceRole.FULL, anna.roleOf(carl))
        // The joining phone knows it from the end of the pairing, the others from the first sync.
        assertEquals(DeviceRole.VIEWER, ben.roleOf(ben))
        assertTrue(ben.pairing.peers.isViewer())
        assertEquals(DeviceRole.VIEWER, carl.roleOf(ben))
        assertFalse(anna.pairing.peers.isViewer() || carl.pairing.peers.isViewer())
    }

    @Test
    fun aJoiningPhoneCannotGiveItselfFullAccess() = runBlocking {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        // Ben's phone says of itself, long before the pairing, that it has full access since much later.
        ben.pairing.peers.renameThisDevice("Ben's phone")
        ben.phone.writer.update(ben.phone.tables.devices, ben.id) {
            it.copy(role = DeviceRole.FULL, roleSetAt = Instant.parse(LATER))
        }

        assertPaired(pair(anna.pairing, ben.pairing, role = DeviceRole.VIEWER))
        send(ben, anna)

        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
        assertEquals(anna.pairing.now, anna.pairing.device(ben.id)?.roleSetAt)
    }

    @Test
    fun aPhoneWithRecordsOfItsOwnCannotJoinWithViewingOnly() = runBlocking {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        ben.phone.addChild("leo", "Leo")

        val (hosted, joined) = pair(anna.pairing, ben.pairing, role = DeviceRole.VIEWER, inviterWaits = true)

        assertEquals(PairingResult.Failed(PairingProblem.VIEWER_HAS_RECORDS), joined)
        assertEquals(PairingResult.Failed(PairingProblem.CANCELLED), hosted)
        assertNull(anna.pairing.device(ben.id))
        // With full access it can.
        assertPaired(pair(anna.pairing, ben.pairing))
    }

    // What a viewer sends

    @Test
    fun aViewerSendsOnlyItsName() = runBlocking {
        val (anna, ben, _) = household()
        ben.phone.addChild("leo", "Leo")
        ben.phone.rename("mia", "Mimi")
        ben.pairing.peers.renameThisDevice("Grandma's tablet")

        val batch = ben.data.changesFor(anna.id, after = 0, limit = 100_000)
        assertEquals(setOf(Tables.DEVICE to ben.id), batch.rows.map { it.table to it.row.id }.toSet())
        send(ben, anna)

        assertNull(anna.phone.child("leo"))
        assertEquals("Mia", anna.phone.child("mia")?.name)
        assertEquals("Grandma's tablet", anna.pairing.device(ben.id)?.name)
        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
    }

    @Test
    fun aViewerReceivesEverything() = runBlocking {
        val (anna, ben, _) = household()
        anna.phone.addChild("leo", "Leo")
        send(anna, ben)
        assertEquals("Leo", ben.phone.child("leo")?.name)
    }

    @Test
    fun theOtherPhonesTakeNothingElseFromAViewer() = runBlocking {
        val (anna, ben, carl) = household()
        val mia = checkNotNull(ben.phone.tables.children.findVersion("mia"))
        val forgedChild = ben.phone.tables.children.versionOf(ChildEntity("leo", "Leo", LocalDate.of(2026, 1, 5)))
            .copy(householdId = mia.householdId, createdAt = farLater(anna.id), updatedAt = farLater(anna.id))
        val renamed = mia.copy(
            updatedAt = farLater(anna.id),
            fields = mia.fields + ("name" to JsonPrimitive("Mimi")),
            clocks = mia.clocks.mapValues { farLater(anna.id) },
        )
        // Its own row with full access, set by Anna's phone as it claims; and Carl's phone removed.
        val own = deviceRow(ben, ben.id)
        val fullAccess = own.copy(
            updatedAt = farLater(anna.id),
            fields = own.fields + ("role" to JsonPrimitive("FULL")) + ("roleSetAt" to JsonPrimitive(LATER)),
            clocks = own.clocks + ("role" to farLater(anna.id)) + ("roleSetAt" to farLater(anna.id)),
        )
        val carls = deviceRow(ben, carl.id)
        val carlRemoved = carls.copy(
            updatedAt = farLater(anna.id),
            fields = carls.fields + ("revokedAt" to JsonPrimitive(LATER)),
            clocks = carls.clocks + ("revokedAt" to farLater(anna.id)),
        )
        sendRows(
            ben,
            anna,
            listOf(
                SentRow(Tables.CHILD, forgedChild, emptySet()),
                SentRow(Tables.CHILD, renamed, emptySet()),
                SentRow(Tables.DEVICE, fullAccess, emptySet()),
                SentRow(Tables.DEVICE, carlRemoved, emptySet()),
            ),
            erased = listOf(ErasedRow(Tables.CHILD, "mia", farLater(anna.id))),
        )

        assertNull(anna.phone.child("leo"))
        assertEquals("Mia", anna.phone.child("mia")?.name)
        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
        assertEquals(setOf(ben.id, carl.id), trusted(anna))
        assertTrue(anna.phone.questions.open.first().isEmpty())
        assertTrue(anna.phone.conflicts().isEmpty())
    }

    @Test
    fun whatAViewerSendsIsNotPassedOnByAnotherPhone() = runBlocking {
        val (anna, ben, carl) = household()
        val dora = devices.add("Dora's phone")
        assertPaired(pair(anna.pairing, dora.pairing, role = DeviceRole.VIEWER))
        send(anna, dora)
        send(anna, ben)
        send(anna, carl)
        val forgedChild = ben.phone.tables.children.versionOf(ChildEntity("leo", "Leo", LocalDate.of(2026, 1, 5)))
            .copy(createdAt = farLater(carl.id), updatedAt = farLater(carl.id))

        // To another viewer, and to a phone with full access: neither takes it, so neither passes it on.
        sendRows(ben, dora, listOf(SentRow(Tables.CHILD, forgedChild, emptySet())))
        sendRows(ben, carl, listOf(SentRow(Tables.CHILD, forgedChild, emptySet())))
        send(dora, anna)
        send(carl, anna)

        assertNull(dora.phone.child("leo"))
        assertNull(carl.phone.child("leo"))
        assertNull(anna.phone.child("leo"))
    }

    @Test
    fun aRoleThatAViewerSetDoesNotCount() = runBlocking {
        val (anna, ben, carl) = household()
        // Carl's phone with viewing only, as Ben's phone would have set it; passed on without a sync check.
        val carls = deviceRow(anna, carl.id)
        val byViewer = carls.copy(
            updatedAt = farLater(ben.id),
            fields = carls.fields + ("role" to JsonPrimitive("VIEWER")) + ("roleSetAt" to JsonPrimitive(LATER)),
            clocks = carls.clocks + ("role" to farLater(ben.id)) + ("roleSetAt" to farLater(ben.id)),
        )
        val batch = ChangeBatch(listOf(SentRow(Tables.DEVICE, byViewer, emptySet())), emptyList(), 1, isLast = true)
        anna.phone.merge.apply(batch)

        assertEquals(DeviceRole.FULL, anna.roleOf(carl))
    }

    /**
     * Carl's phone took a viewer's word before it heard that this phone is one: the role is in doubt then, and Ben's
     * phone does not get full access by that.
     */
    @Test
    fun aViewerStaysOneIfNoRoleCounts() = runBlocking {
        val (anna, ben, carl) = household()
        // As if Dora's phone had made Ben's a viewer after it had become one itself.
        val dora = devices.add("Dora's phone")
        assertPaired(pair(anna.pairing, dora.pairing, role = DeviceRole.VIEWER))
        send(anna, carl)
        val row = deviceRow(carl, ben.id)
        val byViewer = row.copy(
            fields = row.fields + ("roleSetAt" to JsonPrimitive(LATER)),
            clocks = row.clocks + ("role" to farLater(dora.id)) + ("roleSetAt" to farLater(dora.id)),
        )
        carl.phone.tables.devices.updateVersion(byViewer)

        // Any other news about it, without a later role.
        ben.pairing.peers.renameThisDevice("Grandma's tablet")
        send(ben, carl)
        assertEquals("Grandma's tablet", carl.pairing.device(ben.id)?.name)
        assertEquals(DeviceRole.VIEWER, carl.roleOf(ben))
        send(anna, carl)
        assertEquals(DeviceRole.VIEWER, carl.roleOf(ben))
    }

    // Deleted for good

    @Test
    fun aViewerFollowsADeletionAndTheOthersAreAsked() = runBlocking {
        val (anna, ben, carl) = household()
        anna.phone.erasure.eraseChild("mia")

        for (other in listOf(ben, carl)) {
            send(anna, other)
            other.data.finish()
        }

        assertNull(ben.phone.child("mia"))
        assertTrue(ben.phone.questions.open.first().isEmpty())
        assertEquals("Mia", carl.phone.child("mia")?.name)
        assertEquals(listOf("mia"), carl.phone.questions.open.first().map { it.profile.id })
    }

    @Test
    fun aViewerFollowsNoDeletionByAViewer() = runBlocking {
        val (anna, ben, _) = household()
        val dora = devices.add("Dora's phone")
        assertPaired(pair(anna.pairing, dora.pairing, role = DeviceRole.VIEWER))
        send(anna, ben)

        sendRows(dora, ben, emptyList(), erased = listOf(ErasedRow(Tables.CHILD, "mia", farLater(anna.id))))
        ben.data.finish()

        assertEquals("Mia", ben.phone.child("mia")?.name)
    }

    /** What the parents wanted to keep on this phone, while it had full access, stays when it becomes a viewer. */
    @Test
    fun aViewerKeepsWhatWasKeptBefore() = runBlocking {
        val (anna, _, carl) = household()
        anna.phone.erasure.eraseChild("mia")
        send(anna, carl)
        carl.phone.questions.keep(carl.phone.questions.open.first().single().profile)
        assertTrue(anna.pairing.peers.setRole(carl.id, DeviceRole.VIEWER))

        send(anna, carl)
        carl.data.finish()

        assertTrue(carl.pairing.peers.isViewer())
        assertEquals("Mia", carl.phone.child("mia")?.name)
    }

    // Changing the role

    @Test
    fun aPhoneWithFullAccessChangesTheRole() = runBlocking {
        val (anna, ben, carl) = household()
        anna.pairing.now = anna.pairing.now.plusSeconds(60)

        assertTrue(anna.pairing.peers.setRole(ben.id, DeviceRole.FULL))
        send(anna, ben)
        send(anna, carl)
        assertEquals(DeviceRole.FULL, carl.roleOf(ben))
        assertFalse(ben.pairing.peers.isViewer())

        // From now on its changes count.
        ben.phone.addChild("leo", "Leo")
        send(ben, carl)
        assertEquals("Leo", carl.phone.child("leo")?.name)

        // And back.
        carl.pairing.now = anna.pairing.now.plusSeconds(60)
        assertTrue(carl.pairing.peers.setRole(ben.id, DeviceRole.VIEWER))
        send(carl, anna)
        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
    }

    /** As a sync does, from where [to] has read the log of [from] so far. */
    private suspend fun sendNew(from: SyncDevice, to: SyncDevice) {
        to.data.take(from.id, from.data.changesFor(to.id, to.data.readUpTo(from.id), limit = 100_000))
    }

    /** What Ben recorded before Anna made his phone a viewer was refused, but is not lost. */
    @Test
    fun whatWasRefusedArrivesOnceThePhoneHasFullAccessAgain() = runBlocking {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        val carl = devices.add("Carl's phone")
        assertPaired(pair(anna.pairing, ben.pairing))
        assertPaired(pair(anna.pairing, carl.pairing))
        suspend fun syncAll() = repeat(2) {
            for (other in listOf(ben, carl)) {
                // The phone that calls receives first.
                sendNew(other, anna)
                sendNew(anna, other)
            }
            sendNew(ben, carl)
            sendNew(carl, ben)
        }
        syncAll()

        ben.phone.addChild("leo", "Leo")
        anna.pairing.now = anna.pairing.now.plusSeconds(60)
        assertTrue(anna.pairing.peers.setRole(ben.id, DeviceRole.VIEWER))
        syncAll()
        assertTrue(ben.pairing.peers.isViewer())
        assertNull(anna.phone.child("leo"))
        assertNull(carl.phone.child("leo"))

        anna.pairing.now = anna.pairing.now.plusSeconds(60)
        assertTrue(anna.pairing.peers.setRole(ben.id, DeviceRole.FULL))
        syncAll()

        assertEquals("Leo", anna.phone.child("leo")?.name)
        assertEquals("Leo", carl.phone.child("leo")?.name)
    }

    /** Anna's phone made Ben's a viewer before it became one itself. */
    @Test
    fun aRoleStaysIfThePhoneThatSetItBecomesAViewer() = runBlocking {
        val (anna, ben, carl) = household()
        carl.pairing.now = anna.pairing.now.plusSeconds(60)
        assertTrue(carl.pairing.peers.setRole(anna.id, DeviceRole.VIEWER))

        ben.pairing.peers.renameThisDevice("Grandma's tablet")
        send(ben, carl)

        assertEquals("Grandma's tablet", carl.pairing.device(ben.id)?.name)
        assertEquals(DeviceRole.VIEWER, carl.roleOf(ben))
    }

    /** E.g. after it was removed, or restored from a backup: what it has is of that household. */
    @Test
    fun aViewerCanJoinItsHouseholdAsAViewerAgain() = runBlocking {
        val (anna, ben, _) = household()
        assertEquals("Mia", ben.phone.child("mia")?.name)
        assertTrue(anna.pairing.peers.revoke(ben.id))
        send(anna, ben)

        assertPaired(pair(anna.pairing, ben.pairing, role = DeviceRole.VIEWER))

        assertEquals(DeviceRole.VIEWER, anna.roleOf(ben))
        assertTrue(ben.pairing.peers.isViewer())
        assertTrue(ben.id in trusted(anna))
    }

    /** The records of the family that a viewer sees do not get into another household with it. */
    @Test
    fun aViewerJoinsNoOtherHousehold() = runBlocking {
        val (_, ben, _) = household()
        val eve = devices.add("Eve's phone")

        for (role in DeviceRole.entries) {
            val (_, joined) = pair(eve.pairing, ben.pairing, role = role, inviterWaits = true)
            assertEquals(PairingResult.Failed(PairingProblem.VIEWER_OF_OTHER_HOUSEHOLD), joined)
        }

        assertNull(eve.pairing.device(ben.id))
        assertNull(eve.phone.child("mia"))
        assertTrue(ben.pairing.peers.isViewer())
    }

    /** The phone that shows the code decides the role, also of a phone that is a viewer already. */
    @Test
    fun aViewerGetsFullAccessWithACodeOfItsHousehold() = runBlocking {
        val (anna, ben, _) = household()
        anna.pairing.now = anna.pairing.now.plusSeconds(60)

        assertPaired(pair(anna.pairing, ben.pairing, role = DeviceRole.FULL))

        assertEquals(DeviceRole.FULL, anna.roleOf(ben))
        assertFalse(ben.pairing.peers.isViewer())
    }

    @Test
    fun aViewerCannotInviteRemoveOrChangeRoles() = runBlocking {
        val (anna, ben, carl) = household()

        assertFalse(ben.pairing.peers.setRole(carl.id, DeviceRole.VIEWER))
        assertFalse(ben.pairing.peers.revoke(carl.id))
        assertFalse(ben.pairing.peers.rename(anna.id, "Someone"))
        // Nor for itself, on any phone.
        assertFalse(anna.pairing.peers.setRole(anna.id, DeviceRole.VIEWER))
        try {
            ben.pairing.pairing.invite()
            fail("A viewer invited")
        } catch (e: ViewingOnlyException) {
            // As it should.
        }
        assertEquals(DeviceRole.FULL, ben.roleOf(carl))
        assertEquals(setOf(anna.id, carl.id), trusted(ben))
    }

    private companion object {
        /** Long after the tests. */
        const val LATER = "2099-01-01T00:00:00Z"
    }
}
