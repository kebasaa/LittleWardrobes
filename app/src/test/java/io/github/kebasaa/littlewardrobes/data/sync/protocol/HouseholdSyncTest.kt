package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.discovery.PeerAddress
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pair
import io.github.kebasaa.littlewardrobes.data.sync.transport.FrameConnection
import io.github.kebasaa.littlewardrobes.data.sync.transport.PeerTrust
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncNowResult
import io.github.kebasaa.littlewardrobes.ui.sync.status.SyncStatusViewModel
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

    /** The hello of [device] in a sync that reads from the start. */
    private suspend fun helloOf(device: SyncDevice) = SyncMessage.Hello(
        protocol = SyncSession.PROTOCOL,
        schema = device.data.schemaVersion(),
        householdId = device.data.householdId().orEmpty(),
        readUpTo = 0,
    )

    private fun FrameConnection.send(message: SyncMessage) = send(SyncMessage.serializer(), message)

    private fun FrameConnection.receive(): SyncMessage = receive(SyncMessage.serializer())

    /** [caller] connects to [called], which listens, and they say hello. */
    private suspend fun calling(caller: SyncDevice, called: SyncDevice): FrameConnection = withContext(Dispatchers.IO) {
        val port = checkNotNull(called.sync.listeningPort.value)
        caller.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(called.id)).also { connection ->
            connection.send(helloOf(caller))
            assertTrue(connection.receive() is SyncMessage.Hello)
        }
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
        anna.phone.addChild("mia", "Mia", photoAssetId = anna.phone.addPhoto("first photo").id)
        anna.phone.addChild("leo", "Leo", photoAssetId = anna.phone.addPhoto("second photo").id)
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
        // Another phone at Ben's address is not taken for Ben: its certificate is not the one paired. Neither
        // phone gets anything from the other.
        val annasRows = anna.phone.rows()
        val strangersRows = stranger.phone.rows()
        stranger.listening {
            val problem = anna.sync.syncWith(anna.deviceOf(ben), listOfNotNull(stranger.address()))
            assertEquals(SyncProblem.NOT_FOUND, problem)
        }
        assertEquals(annasRows, anna.phone.rows())
        assertEquals(strangersRows, stranger.phone.rows())
        assertTrue(stranger.sync.state.value.problems.isEmpty())

        // Once Ben has removed Anna from the household, its listener refuses Anna's certificate, and Anna gets
        // nothing from it.
        ben.pairing.peers.revoke(anna.id)
        ben.listening {
            val port = checkNotNull(ben.sync.listeningPort.value)
            withContext(Dispatchers.IO) {
                assertThrows(IOException::class.java) {
                    anna.transport.connect(PairingPhone.LOOPBACK, port, PeerTrust.only(ben.id)).close()
                }
            }
        }
        val round = syncNow(anna, ben)

        // Refused, unless the connection was reset before the reason arrived.
        val problem = round.failed[ben.id]
        assertTrue("$problem", problem == SyncProblem.NOT_PAIRED || problem == SyncProblem.NOT_FOUND)
        assertNull(anna.phone.child("mia"))
        assertEquals(annasRows, anna.phone.rows())
        assertNull(anna.pairing.syncPeer(ben.id)?.lastSyncAt)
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

        // The call that the other phone could not take is Busy; the other one does the whole sync, both ways.
        val problems = fromAnna.failed.values + fromBen.failed.values
        assertTrue(problems.toString(), problems.all { it == SyncProblem.BUSY })
        assertTrue(fromAnna.synced.isNotEmpty() || fromBen.synced.isNotEmpty())
        assertSame(anna, ben)
        assertNotNull(anna.phone.child("leo"))
        assertNotNull(ben.phone.child("mia"))
    }

    @Test
    fun aPhoneThatIsBusyWithTheOtherOneSaysSoAndNothingIsExchanged() = runBlocking {
        val (anna, ben) = pairedTwo()
        ben.phone.addChild("mia", "Mia")

        // A sync of Anna's phone with Ben's is still running on Anna's.
        val running = anna.sync.lockOf(ben.id)
        running.lock()
        val round = try {
            syncNow(anna, ben)
        } finally {
            running.unlock()
        }
        assertEquals(mapOf(ben.id to SyncProblem.BUSY), round.failed)
        assertTrue(round.synced.isEmpty())
        assertEquals(SyncNowResult.BUSY, SyncStatusViewModel.resultOf(round))

        // Or on the phone that is called: the one with the smaller device ID answers Busy at once.
        val (smaller, larger) = listOf(anna, ben).sortedBy { it.id }
        val answering = smaller.sync.lockOf(larger.id)
        answering.lock()
        val problem = try {
            smaller.listening { larger.sync.syncWith(larger.deviceOf(smaller), listOfNotNull(smaller.address())) }
        } finally {
            answering.unlock()
        }
        assertEquals(SyncProblem.BUSY, problem)
        assertEquals(SyncProblem.BUSY, larger.sync.state.value.problems[smaller.id])

        assertNull(anna.phone.child("mia"))
        assertNull(anna.pairing.syncPeer(ben.id)?.lastSyncAt)
        assertNull(ben.pairing.syncPeer(anna.id)?.lastSyncAt)
    }

    /** "Sync now" goes on without the screen that started it, and says what it did. */
    @Test
    fun syncNowRunsByItself() = runBlocking {
        val (anna, ben) = pairedTwo()
        ben.phone.addChild("mia", "Mia")

        ben.listening {
            anna.sync.start()
            val done = withTimeout(SyncDevice.WAIT_MILLIS) { anna.sync.manual.first { !it.isRunning } }
            assertEquals(listOf(ben.id), done.last?.synced)
            assertFalse(done.wasStopped)
        }
        assertNotNull(anna.phone.child("mia"))
        anna.sync.forgetLast()
        assertEquals(ManualSync(), anna.sync.manual.value)

        // Stopped at once: nothing hangs.
        anna.sync.start()
        anna.sync.stop()
        val stopped = withTimeout(SyncDevice.WAIT_MILLIS) { anna.sync.manual.first { !it.isRunning } }
        assertTrue(stopped.wasStopped || stopped.last != null)
    }

    /** One that this phone only heard of from another waits for "Sync now". */
    @Test
    fun onlyThePhonePairedHereIsNewlyPaired() = runBlocking {
        val (anna, ben) = pairedTwo()
        val carl = devices.add("Carl's phone")
        pair(anna.pairing, carl.pairing)
        syncNow(anna, ben)

        assertTrue(carl.id in ben.pairing.peers.trusted.first().map { it.id })
        assertFalse(ben.pairing.peers.pairedHere(carl.id))
        assertTrue(ben.pairing.peers.pairedHere(anna.id))
        assertTrue(anna.pairing.peers.pairedHere(carl.id))
    }

    @Test
    fun stopEndsTheSyncButNotTheListener() = runBlocking {
        val (anna, ben) = pairedTwo()
        // Where Ben's phone finds Anna's, a listener with Anna's key takes the call and never answers.
        val silent = withContext(Dispatchers.IO) { anna.transport.listen(PeerTrust.only(ben.id), 0) }
        devices.network.elsewhere[anna.id] = PeerAddress(PairingPhone.LOOPBACK, silent.port)
        val taken = async(Dispatchers.IO) { silent.accept() }
        // The first sync with a phone that has just been paired starts while the app is open.
        val open = launch(Dispatchers.IO) { ben.sync.whileOpen() }
        try {
            withTimeout(SyncDevice.WAIT_MILLIS) { ben.sync.state.first { anna.id in it.running } }
            withTimeout(SyncDevice.WAIT_MILLIS) { ben.sync.listeningPort.first { it != null } }

            ben.sync.stop()

            // At once, and not when the connection times out.
            withTimeout(STOP_MILLIS) { ben.sync.state.first { it.problems[anna.id] == SyncProblem.STOPPED } }
            assertTrue(open.isActive)
            assertNotNull(ben.sync.listeningPort.value)

            // It still answers.
            devices.network.elsewhere.clear()
            anna.phone.addChild("mia", "Mia")
            assertNull(anna.sync.syncWith(anna.deviceOf(ben), listOfNotNull(ben.address())))
            assertNotNull(ben.phone.child("mia"))
        } finally {
            open.cancelAndJoin()
            withContext(Dispatchers.IO) {
                taken.await().close()
                silent.close()
            }
        }
    }

    @Test
    fun stopOnThePhoneThatAnswersEndsItAtOnce() = runBlocking {
        val (anna, ben) = pairedTwo()
        anna.phone.addChild("mia", "Mia")

        anna.listening {
            calling(ben, anna).use { connection ->
                // Ben's phone asks for nothing more: Anna's waits for it.
                withTimeout(SyncDevice.WAIT_MILLIS) { anna.sync.state.first { ben.id in it.running } }

                anna.sync.stop()

                withTimeout(STOP_MILLIS) { anna.sync.state.first { it.problems[ben.id] == SyncProblem.STOPPED } }
                // The connection is closed: reading ends well before its timeout.
                val started = System.nanoTime()
                withContext(Dispatchers.IO) { runCatching { connection.receive() } }
                assertTrue((System.nanoTime() - started) / 1_000_000 < STOP_MILLIS)
            }
            assertNotNull(anna.sync.listeningPort.value)
        }
        assertNull(anna.pairing.syncPeer(ben.id)?.lastSyncAt)
    }

    @Test
    fun aSyncThatHasStartedGoesOnWhenTheListenerStops() = runBlocking {
        val (anna, ben) = pairedTwo()
        anna.phone.addChild("mia", "Mia")

        val connection = anna.listening { calling(ben, anna) }
        withTimeout(SyncDevice.WAIT_MILLIS) { anna.sync.listeningPort.first { it == null } }

        // Ben's phone goes on as in a sync: all of Anna's changes, then nothing of its own.
        withContext(Dispatchers.IO) {
            connection.use {
                var after = 0L
                do {
                    connection.send(SyncMessage.Pull(after, limit = 100))
                    val batch = (connection.receive() as SyncMessage.Changes).batch
                    ben.data.take(anna.id, batch)
                    after = batch.lastSeq
                } while (!batch.isLast)
                connection.send(SyncMessage.YourTurn)
                val asked = connection.receive() as SyncMessage.Pull
                connection.send(SyncMessage.Changes(ChangeBatch(emptyList(), emptyList(), asked.after, isLast = true)))
                assertEquals(SyncMessage.Done, connection.receive())
                connection.send(SyncMessage.Done)
            }
        }

        assertNotNull(ben.phone.child("mia"))
        withTimeout(SyncDevice.WAIT_MILLIS) { anna.sync.state.first { ben.id !in it.running } }
        assertNotNull(anna.pairing.syncPeer(ben.id)?.lastSyncAt)
        assertNull(anna.sync.state.value.problems[ben.id])
    }

    @Test
    fun aFileThatIsMissingOrNotTheRightOneIsNotTaken() = runBlocking {
        val (anna, ben) = pairedTwo()
        val gone = anna.phone.addPhoto("a photo whose file is gone")
        val changed = anna.phone.addPhoto("a photo whose file has changed")
        val fine = anna.phone.addPhoto("a photo that is fine")
        anna.phone.addChild("mia", "Mia", photoAssetId = gone.id)
        anna.phone.addChild("leo", "Leo", photoAssetId = changed.id)
        anna.phone.addChild("ida", "Ida", photoAssetId = fine.id)
        withContext(Dispatchers.IO) {
            assertTrue(checkNotNull(anna.phone.mediaFiles.find(gone.sha256)).delete())
            checkNotNull(anna.phone.mediaFiles.find(changed.sha256)).writeText("other")
        }

        val round = syncNow(ben, anna)

        assertEquals(listOf(anna.id), round.synced)
        assertNotNull(ben.phone.mediaFiles.find(fine.sha256))
        assertNull(ben.phone.mediaFiles.find(gone.sha256))
        assertNull(ben.phone.mediaFiles.find(changed.sha256))
        // They are asked for again in the next sync.
        assertEquals(setOf(gone.sha256, changed.sha256), ben.data.missingMedia().map { it.sha256 }.toSet())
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
        // The household that Ben's phone left stays there as a removed row; no other phone takes it.
        val bensRows = ben.phone.rows().filterNot { it.table == Tables.HOUSEHOLD && it.row.id == bensOwn }
        assertEquals(anna.phone.rows(), bensRows.toSet())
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

    private companion object {
        /** A stop ends a sync well before a read times out (`PairingPhone.TIMEOUTS`). */
        const val STOP_MILLIS = 2_000L
    }
}
