package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportPhone
import io.github.kebasaa.littlewardrobes.data.backup.restore.export
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.merge.sync
import io.github.kebasaa.littlewardrobes.data.merge.syncAll
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Conflicts end to end (SYNC-14, WP-11.3): whichever way the parents decide, the result reaches every phone, and the
 * question is not asked again, here or there. With three phones, an edit against a removal, a child that is deleted
 * for good afterwards, and a file.
 */
@RunWith(RobolectricTestRunner::class)
class ConflictScenariosTest {
    @get:Rule
    val phones = SyncPhones()

    private val a by lazy { phones.add("a") }
    private val b by lazy { phones.add("b") }
    private val c by lazy { phones.add("c") }

    private fun SyncPhone.later(): SyncPhone = phones.later(this)

    private fun SyncPhone.review() = SyncConflicts(db, tables, writer)

    private suspend fun SyncPhone.open(): List<OpenConflict> = review().open.first()

    /** The phones that ask, each with its question. */
    private suspend fun asking(vararg on: SyncPhone): List<Pair<SyncPhone, OpenConflict>> =
        on.flatMap { phone -> phone.open().map { phone to it } }

    private suspend fun names(vararg on: SyncPhone): Set<String?> = on.map { it.child("mia")?.name }.toSet()

    /** Mia on all [on], renamed on "a" and, a little later, on "b", without knowing of each other. */
    private suspend fun renamedOnTwo(vararg on: SyncPhone) {
        a.addChild("mia", "Mia")
        syncAll(*on)
        a.later().rename("mia", "Mia Rose")
        b.later().rename("mia", "Mia R.")
    }

    // Three phones

    @Test
    fun withThreePhonesTheQuestionIsAskedOnceAndTheAnswerReachesAll() = runTest {
        renamedOnTwo(a, b, c)
        // "c" hears of both before "a" and "b" hear of each other.
        sync(a, c)
        sync(b, c)
        syncAll(a, b, c)

        val (phone, conflict) = asking(a, b, c).single()
        assertEquals("name", conflict.field)
        assertEquals("Mia R.", phone.child("mia")?.name)
        phone.review().takeOther(conflict.id)
        syncAll(a, b, c)

        assertEquals(setOf("Mia Rose"), names(a, b, c))
        assertTrue(asking(a, b, c).isEmpty())
        // Not again, whatever else is synced.
        a.later().measure("m", "mia")
        syncAll(a, b, c)
        assertTrue(asking(a, b, c).isEmpty())
    }

    @Test
    fun withThreePhonesKeepingTheValueIsTheEndOfIt() = runTest {
        renamedOnTwo(a, b, c)
        sync(a, c)
        sync(b, c)
        syncAll(a, b, c)

        val (phone, conflict) = asking(a, b, c).single()
        phone.review().keep(conflict.id)
        syncAll(a, b, c)

        assertEquals(setOf("Mia R."), names(a, b, c))
        assertTrue(asking(a, b, c).isEmpty())
    }

    // The same question on two phones, through a file

    /** The question is on "b", and through an export of "b" on "a" too. */
    private suspend fun askedOnBoth() {
        renamedOnTwo(a, b)
        sync(a, b)
        assertEquals(listOf(b), asking(a, b).map { it.first })
        ImportPhone(a).take(b.export())
        assertEquals(listOf(a, b), asking(a, b).map { it.first })
    }

    @Test
    fun keepingOnOnePhoneEndsTheSameQuestionOnTheOther() = runTest {
        askedOnBoth()
        b.review().keep(b.open().single().id)
        syncAll(a, b)

        assertEquals(setOf("Mia R."), names(a, b))
        assertTrue(asking(a, b).isEmpty())
    }

    @Test
    fun takingTheOtherValueOnOnePhoneEndsTheSameQuestionOnTheOther() = runTest {
        askedOnBoth()
        a.review().takeOther(a.open().single().id)
        syncAll(a, b)

        assertEquals(setOf("Mia Rose"), names(a, b))
        assertTrue(asking(a, b).isEmpty())
    }

    // An edit against a removal

    private suspend fun measurementOfMia() {
        a.addChild("mia", "Mia")
        a.measure("m", "mia", heightCm = 60.0)
        syncAll(a, b)
    }

    private suspend fun SyncPhone.isRemoved(id: String): Boolean =
        checkNotNull(db.measurementDao().findById(id)).sync.deletedAt != null

    @Test
    fun aRemovalAfterAnEditCanBeUndoneEverywhere() = runTest {
        measurementOfMia()
        a.later().writer.update(a.tables.measurements, "m") { it.copy(heightCm = 61.0) }
        b.later().writer.remove(b.tables.measurements, "m")
        syncAll(a, b)

        val (phone, conflict) = asking(a, b).single()
        assertEquals(SyncMeta.DELETED_AT, conflict.field)
        assertTrue(a.isRemoved("m") && b.isRemoved("m"))
        phone.review().takeOther(conflict.id)
        syncAll(a, b)

        for (each in listOf(a, b)) {
            assertTrue(!each.isRemoved("m"))
            assertEquals(61.0, each.db.measurementDao().findById("m")?.heightCm)
        }
        assertTrue(asking(a, b).isEmpty())
    }

    @Test
    fun anEditAfterARemovalCanBeRemovedEverywhere() = runTest {
        measurementOfMia()
        a.later().writer.remove(a.tables.measurements, "m")
        b.later().writer.update(b.tables.measurements, "m") { it.copy(heightCm = 61.0) }
        syncAll(a, b)

        val (phone, conflict) = asking(a, b).single()
        assertEquals(SyncMeta.DELETED_AT, conflict.field)
        assertTrue(!a.isRemoved("m") && !b.isRemoved("m"))
        phone.review().takeOther(conflict.id)
        syncAll(a, b)

        assertTrue(a.isRemoved("m") && b.isRemoved("m"))
        assertTrue(asking(a, b).isEmpty())
    }

    @Test
    fun keepingAfterAnEditAgainstARemovalIsTheEndOfIt() = runTest {
        measurementOfMia()
        a.later().writer.remove(a.tables.measurements, "m")
        b.later().writer.update(b.tables.measurements, "m") { it.copy(heightCm = 61.0) }
        syncAll(a, b)

        val (phone, conflict) = asking(a, b).single()
        phone.review().keep(conflict.id)
        syncAll(a, b)

        assertTrue(!a.isRemoved("m") && !b.isRemoved("m"))
        assertTrue(asking(a, b).isEmpty())
    }

    // A child deleted for good afterwards

    @Test
    fun theQuestionsAboutAChildDeletedForGoodGoWithIt() = runTest {
        measurementOfMia()
        a.later().writer.update(a.tables.measurements, "m") { it.copy(heightCm = 61.0) }
        b.later().writer.update(b.tables.measurements, "m") { it.copy(heightCm = 62.0) }
        syncAll(a, b)
        val (asks, _) = asking(a, b).single()
        val other = if (asks === a) b else a

        // Deleted on the phone without the question: the other one asks about the deletion first.
        other.later().erasure.eraseChild("mia")
        syncAll(a, b)
        val mia = ProfileKey(ProfileKind.CHILD, "mia")
        assertEquals(listOf(mia), asks.questions.open.first().map { it.profile })
        asks.questions.delete(mia)
        syncAll(a, b)

        assertTrue(asking(a, b).isEmpty())
        assertTrue(a.questions.open.first().isEmpty() && b.questions.open.first().isEmpty())
        assertNull(a.child("mia"))
        assertNull(b.child("mia"))
    }

    @Test
    fun aQuestionAboutAChildDeletedForGoodHereIsNotAsked() = runTest {
        measurementOfMia()
        a.later().writer.update(a.tables.measurements, "m") { it.copy(heightCm = 61.0) }
        b.later().writer.update(b.tables.measurements, "m") { it.copy(heightCm = 62.0) }
        syncAll(a, b)
        val (asks, _) = asking(a, b).single()

        val other = if (asks === a) b else a

        asks.later().erasure.eraseChild("mia")
        assertTrue(asks.open().isEmpty())

        // The other phone keeps Mia: it never had the question, and does not get it now.
        syncAll(a, b)
        other.questions.keep(ProfileKey(ProfileKind.CHILD, "mia"))
        syncAll(a, b)
        assertTrue(asking(a, b).isEmpty())
        assertEquals(62.0, other.db.measurementDao().findById("m")?.heightCm)
    }

    // A file

    @Test
    fun aQuestionFromAFileIsAnsweredOnceAndNotAskedAgain() = runTest {
        renamedOnTwo(a, b)
        val file = a.export()
        val importer = ImportPhone(b)
        importer.take(file)

        val conflict = b.open().single()
        assertEquals("name", conflict.field)
        assertEquals("Mia R.", b.child("mia")?.name)
        b.review().takeOther(conflict.id)
        assertEquals("Mia Rose", b.child("mia")?.name)

        // The same file again asks nothing.
        importer.take(file)
        assertTrue(b.open().isEmpty())
        syncAll(a, b)
        assertEquals(setOf("Mia Rose"), names(a, b))
        assertTrue(asking(a, b).isEmpty())
    }

    @Test
    fun anAnsweredQuestionDoesNotComeBackWithAnOlderFile() = runTest {
        renamedOnTwo(a, b)
        sync(a, b)
        val (phone, conflict) = asking(a, b).single()
        val older = phone.export()
        phone.review().keep(conflict.id)

        ImportPhone(phone).take(older)

        assertTrue(phone.open().isEmpty())
        assertNotNull(phone.child("mia"))
    }
}
