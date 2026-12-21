package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pair
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerTrust
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Phones of a household sync over TLS on the loopback address, each with its own key and database (work_plan.md
 * B8 "Protocol", WP-9.4): they end with the same rows, files included; what both changed is there to review; a sync
 * that broke off goes on where it stopped; a phone that is not paired gets nothing.
 */
@RunWith(RobolectricTestRunner::class)
class HouseholdSyncTest {
    private val phones = SyncPhones()
    private val devices = SyncDevices(phones)

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(phones).around(devices)

    private suspend fun pairedTwo(): Pair<SyncDevice, SyncDevice> {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        pair(anna.pairing, ben.pairing)
        return anna to ben
    }

    /** [caller] syncs with every phone it has paired, while [called] listens. */
    private suspend fun syncNow(caller: SyncDevice, called: SyncDevice): SyncRound =
        called.listening { caller.sync.syncNow() }

    private suspend fun assertSame(one: SyncDevice, other: SyncDevice) {
        assertEquals(one.phone.rows(), other.phone.rows())
    }

    @Test
    fun twoPhonesEndWithTheSameRowsAfterChangingThemAtTheSameTime() = runBlocking {
        val (anna, ben) = pairedTwo()
        anna.phone.addChild("mia", "Mia")
        anna.phone.measure("m1", "mia")

        assertEquals(listOf(ben.id), syncNow(anna, ben).synced)
        assertNotNull(ben.phone.child("mia"))

        // Both change the name; Anna removes a measurement and adds a photo, Ben adds a measurement.
        phones.later(anna.phone).rename("mia", "Mia Rose")
        anna.phone.writer.remove(anna.phone.tables.measurements, "m1")
        val photo = anna.phone.addPhoto("a photo of Mia")
        anna.phone.writer.update(anna.phone.tables.children, "mia") { it.copy(photoAssetId = photo.id) }
        phones.later(ben.phone).rename("mia", "Mia R.")
        ben.phone.measure("m2", "mia", heightCm = 61.0)

        val round = syncNow(ben, anna)

        assertEquals(listOf(anna.id), round.synced)
        assertSame(anna, ben)
        assertEquals("Mia R.", anna.phone.child("mia")?.name)
        assertNotNull(ben.phone.db.measurementDao().findById("m1")?.sync?.deletedAt)
        assertNotNull(anna.phone.db.measurementDao().findById("m2"))
        assertEquals(photo.id, ben.phone.child("mia")?.photoAssetId)
        assertNotNull(ben.phone.mediaFiles.find(photo.sha256))
        assertTrue(ben.broughtSomething.get() > 0)
        for ((device, other) in listOf(anna to ben, ben to anna)) {
            val peer = checkNotNull(device.pairing.syncPeer(other.id))
            assertNotNull(peer.lastSyncAt)
            assertTrue(peer.lastSeq > 0)
            assertTrue(device.sync.state.value.problems.isEmpty())
        }

        // The name is the one thing to review; the other value can be taken, on all phones.
        val open = anna.conflicts.open.first() + ben.conflicts.open.first()
        assertEquals(listOf(Tables.CHILD to "name"), open.map { it.table to it.field }.distinct())
        val owner = if (anna.conflicts.open.first().isNotEmpty()) anna else ben
        owner.conflicts.takeOther(owner.conflicts.open.first().first().id)
        assertEquals("Mia Rose", owner.phone.child("mia")?.name)

        syncNow(anna, ben)

        assertSame(anna, ben)
        assertEquals("Mia Rose", anna.phone.child("mia")?.name)
        assertTrue(anna.conflicts.open.first().isEmpty())
        assertTrue(ben.conflicts.open.first().isEmpty())
    }

    @Test
    fun aSyncThatBrokeOffGoesOnWhereItStopped() = runBlocking {
        val (anna, ben) = pairedTwo()
        repeat(10) { ben.phone.addChild("child-$it", "Child $it") }

        // Anna reads one part of Ben's changes, then the connection breaks.
        val firstPart = ben.listening {
            val port = checkNotNull(ben.sync.listeningPort.value)
            val batch = withContext(Dispatchers.IO) {
                anna.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(ben.id)).use { connection ->
                    val hello = SyncMessage.Hello(
                        protocol = SyncSession.PROTOCOL,
                        schema = anna.data.schemaVersion(),
                        householdId = anna.data.householdId().orEmpty(),
                        readUpTo = 0,
                    )
                    connection.send(SyncMessage.serializer(), hello)
                    assertTrue(connection.receive(SyncMessage.serializer()) is SyncMessage.Hello)
                    connection.send(SyncMessage.serializer(), SyncMessage.Pull(after = 0, limit = 4))
                    val changes = connection.receive(SyncMessage.serializer()) as SyncMessage.Changes
                    anna.data.take(ben.id, changes.batch)
                    changes.batch
                }
            }
            withTimeout(SyncDevice.WAIT_MILLIS) {
                ben.sync.state.first { it.problems[anna.id] == SyncProblem.BROKEN_OFF }
            }
            batch
        }
        assertFalse(firstPart.isLast)
        val readUpTo = anna.data.readUpTo(ben.id)
        assertEquals(firstPart.lastSeq, readUpTo)
        assertTrue(readUpTo > 0)
        // Not everything has come yet.
        assertTrue((0 until 10).any { anna.phone.child("child-$it") == null })

        // The next sync asks only for what came after it.
        val rest = ben.data.changesFor(anna.id, after = readUpTo, limit = 10_000).rows.size
        val received = ben.listening {
            val port = checkNotNull(ben.sync.listeningPort.value)
            withContext(Dispatchers.IO) {
                anna.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(ben.id)).use { connection ->
                    val session = SyncSession(connection, anna.data, batchSize = 100)
                    assertTrue(session.call())
                    session.received
                }
            }
        }

        assertEquals(rest, received)
        assertTrue(rest < ben.data.changesFor(anna.id, after = 0, limit = 10_000).rows.size)
        assertSame(anna, ben)
        assertTrue((0 until 10).all { anna.phone.child("child-$it") != null })
    }

    @Test
    fun aSyncSaysHowFarItIs() = runBlocking {
        val (anna, ben) = pairedTwo()
        anna.phone.addChild("mia", "Mia")
        anna.phone.addPhoto("first photo")
        anna.phone.addPhoto("second photo")
        val steps = Collections.synchronizedList(mutableListOf<SyncProgress>())

        anna.listening {
            val port = checkNotNull(anna.sync.listeningPort.value)
            withContext(Dispatchers.IO) {
                ben.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(anna.id)).use { connection ->
                    assertTrue(SyncSession(connection, ben.data, onProgress = { steps += it }).call())
                }
            }
        }

        val shown = steps.toList()
        // The changes with their total from the first part on, then the files, then what goes back.
        val changes = shown.filter { it.step == SyncStep.CHANGES }.drop(1)
        assertTrue(shown.toString(), changes.isNotEmpty() && changes.all { it.total != null && it.done <= it.total!! })
        assertEquals(changes.last().total, changes.last().done)
        val media = shown.filter { it.step == SyncStep.MEDIA }
        assertEquals((0..2).map { SyncProgress(SyncStep.MEDIA, it, 2) }, media)
        val last = shown.last()
        assertEquals(SyncStep.SENDING, last.step)
        assertEquals(last.total ?: 0, last.done)
    }

    @Test
    fun aPhoneThatIsNotPairedGetsNothing() = runBlocking {
        val (anna, ben) = pairedTwo()
        val stranger = devices.add("Stranger's phone")
        ben.phone.addChild("mia", "Mia")

        // A phone that Ben has not paired cannot connect to it.
        ben.listening {
            val port = checkNotNull(ben.sync.listeningPort.value)
            withContext(Dispatchers.IO) {
                assertThrows(IOException::class.java) {
                    stranger.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(ben.id)).close()
                }
            }
        }
        // Another phone at Ben's address is not taken for Ben: its certificate is not the one paired.
        stranger.listening {
            val problem = anna.sync.syncWith(anna.deviceOf(ben), listOfNotNull(stranger.address()))
            assertEquals(SyncProblem.NOT_FOUND, problem)
        }
        assertNull(stranger.phone.child("mia"))

        // Once Ben has removed Anna from the household, Anna gets nothing from it.
        ben.pairing.peers.revoke(anna.id)
        val round = syncNow(anna, ben)

        assertTrue(ben.id in round.failed)
        assertNull(anna.phone.child("mia"))
    }

    @Test
    fun twoPhonesThatCallEachOtherAtOnceBothEndWell() = runBlocking {
        val (anna, ben) = pairedTwo()
        anna.phone.addChild("mia", "Mia")
        ben.phone.addChild("leo", "Leo")

        val (fromAnna, fromBen) = anna.listening {
            ben.listening {
                coroutineScope {
                    val one = async(Dispatchers.IO) { anna.sync.syncNow() }
                    val other = async(Dispatchers.IO) { ben.sync.syncNow() }
                    one.await() to other.await()
                }
            }
        }

        assertTrue(fromAnna.failed.isEmpty())
        assertTrue(fromBen.failed.isEmpty())
        assertSame(anna, ben)
        assertNotNull(anna.phone.child("leo"))
        assertNotNull(ben.phone.child("mia"))
    }

    @Test
    fun aPhoneThatJoinsBringsItsRecordsIntoTheHousehold() = runBlocking {
        val anna = devices.add("Anna's phone")
        val ben = devices.add("Ben's phone")
        anna.phone.addChild("mia", "Mia")
        ben.phone.addChild("leo", "Leo")
        val bensOwn = checkNotNull(ben.pairing.household()).id

        pair(anna.pairing, ben.pairing)

        val household = checkNotNull(anna.pairing.household()).id
        assertNotEquals(bensOwn, household)
        assertEquals(household, ben.pairing.household()?.id)
        assertEquals(household, ben.phone.db.childDao().findById("leo")?.sync?.householdId)

        syncNow(ben, anna)

        assertEquals(household, anna.phone.db.childDao().findById("leo")?.sync?.householdId)
        assertEquals(household, ben.phone.db.childDao().findById("mia")?.sync?.householdId)
        assertSame(anna, ben)
    }

    @Test
    fun afterAnImportEachPhoneIsReadFromTheStart() = runBlocking {
        val (anna, ben) = pairedTwo()
        ben.phone.addChild("mia", "Mia")
        syncNow(anna, ben)
        assertTrue(anna.data.readUpTo(ben.id) > 0)

        anna.phone.db.syncPeerDao().readAllAgain()

        assertEquals(0L, anna.data.readUpTo(ben.id))
        assertNotNull(anna.pairing.syncPeer(ben.id)?.lastSyncAt)
    }
}
