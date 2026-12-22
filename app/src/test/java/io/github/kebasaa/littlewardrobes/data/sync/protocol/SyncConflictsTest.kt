package io.github.kebasaa.littlewardrobes.data.sync.protocol

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.merge.syncAll
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.ui.sync.conflicts.ConflictTexts
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * What the parents review after syncing (SYNC-11), and the twins that one phone entered and the other only partly
 * (work_plan.md WP-9.4, from WP-5.4).
 */
@RunWith(RobolectricTestRunner::class)
class SyncConflictsTest {
    @get:Rule
    val phones = SyncPhones()

    private val a by lazy { phones.add("a") }
    private val b by lazy { phones.add("b") }

    private fun SyncPhone.later(): SyncPhone = phones.later(this)

    private fun SyncPhone.review() = SyncConflicts(db, tables, writer)

    private suspend fun open(vararg on: SyncPhone): List<OpenConflict> = on.flatMap { it.review().open.first() }

    /** The phone that noted the conflict, and the conflict. */
    private suspend fun firstOpen(): Pair<SyncPhone, OpenConflict> =
        listOf(a, b).firstNotNullOf { phone -> phone.review().open.first().firstOrNull()?.let { phone to it } }

    @Test
    fun aMilestoneConflictIsAskedInWords() = runTest {
        a.addChild("mia", "Mia")
        val key = MilestoneRecordEntity.builtInKey("social.wave")
        val id = FixedIds.milestoneRecord("mia", key)
        a.writer.add(a.tables.milestoneRecords, MilestoneRecordEntity(id, "mia", key))
        syncAll(a, b)
        a.later().writer.update(a.tables.milestoneRecords, id) { it.copy(date = LocalDate.of(2026, 11, 3)) }
        b.later().writer.update(b.tables.milestoneRecords, id) { it.copy(approxAgeMonths = 9) }
        syncAll(a, b)

        val (phone, conflict) = firstOpen()
        assertEquals(MergeRules.Achieved.name, conflict.field)
        val text = ConflictTexts(RuntimeEnvironment.getApplication(), phone.db).textOf(conflict, SyncPhone.day)

        assertEquals("Mia", text.title)
        assertTrue(text.question, text.question.startsWith("Waving goodbye: "))
        assertTrue(text.question, text.question.contains("Nov 3, 2026"))
        assertTrue(text.question, text.question.contains("9 months"))
        assertFalse(text.isRemoval)
    }

    @Test
    fun theOtherValueCanBeTakenAndWhatIsDecidedIsNotAskedAgain() = runTest {
        a.addChild("mia", "Mia")
        syncAll(a, b)
        a.later().rename("mia", "Mia Rose")
        b.later().rename("mia", "Mia R.")
        syncAll(a, b)
        assertEquals(listOf("name"), open(a, b).map { it.field }.distinct())
        val (phone, conflict) = firstOpen()

        phone.review().takeOther(conflict.id)
        syncAll(a, b)

        assertEquals("Mia Rose", a.child("mia")?.name)
        assertEquals("Mia Rose", b.child("mia")?.name)
        assertTrue(open(a, b).isEmpty())
    }

    /** Settled on the normal screen: it leaves the review, and choosing there still ends the question. */
    @Test
    fun aValueThatWasChangedSinceIsNotAsked() = runTest {
        a.addChild("mia", "Mia")
        syncAll(a, b)
        a.later().rename("mia", "Mia Rose")
        b.later().rename("mia", "Mia R.")
        syncAll(a, b)
        val (phone, conflict) = firstOpen()

        phone.review().open.test {
            assertEquals(listOf(conflict.id), awaitItem().map { it.id })
            phone.later().rename("mia", "Mia Rosa")
            assertEquals(emptyList<OpenConflict>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        phone.review().takeOther(conflict.id)

        assertEquals("Mia Rosa", phone.child("mia")?.name)
        assertNotNull(phone.db.syncConflictDao().findById(conflict.id)?.resolvedAt)
    }

    @Test
    fun theOrderOfAListIsNotAsked() = runTest {
        a.addChild("mia", "Mia")
        syncAll(a, b)
        a.later().writer.update(a.tables.children, "mia") { it.copy(sortOrder = 3) }
        b.later().writer.update(b.tables.children, "mia") { it.copy(sortOrder = 5) }
        syncAll(a, b)

        assertTrue(SyncConflicts.isLeftOut(Tables.CHILD, "sortOrder"))
        assertTrue(open(a, b).isEmpty())
    }

    /** One phone enters the birth of both twins, the other, before they sync, only of the first. */
    private suspend fun twins(bothFirst: Boolean) {
        val id = a.pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, null))).id
        syncAll(a, b)
        val both = mapOf(1 to BabyBirth(SyncPhone.day, "Mia"), 2 to BabyBirth(SyncPhone.day, "Noah"))
        val one = mapOf(1 to BabyBirth(SyncPhone.day, "Mia"))
        if (bothFirst) {
            a.later().pregnancies.recordBirth(id, both)
            b.later().pregnancies.recordBirth(id, one)
        } else {
            b.later().pregnancies.recordBirth(id, one)
            a.later().pregnancies.recordBirth(id, both)
        }
        syncAll(a, b)

        assertEquals(a.rows(), b.rows())
        for (phone in listOf(a, b)) {
            val second = checkNotNull(phone.child(FixedIds.expectedBaby(id, 2)))
            assertEquals("Noah", second.name)
            assertEquals(SyncPhone.day, second.birthDate)
            assertNull(second.archivedAt)
            assertNotNull(phone.child(FixedIds.expectedBaby(id, 1))?.birthDate)
            val pregnancy = checkNotNull(phone.db.pregnancyDao().findById(id))
            assertEquals(PregnancyStatus.BORN, pregnancy.status)
            assertEquals(2, pregnancy.babyCount)
        }
        // Nothing to ask: the births say how many babies there are.
        val asked = open(a, b)
        assertTrue(asked.toString(), asked.none { it.table == Tables.PREGNANCY || it.field == MergeRules.ARCHIVED_AT })
    }

    @Test
    fun twinsEnteredOnOnePhoneAreBothBornWhenTheOtherWasLater() = runTest { twins(bothFirst = true) }

    @Test
    fun twinsEnteredOnOnePhoneAreBothBornWhenTheOtherWasEarlier() = runTest { twins(bothFirst = false) }
}
