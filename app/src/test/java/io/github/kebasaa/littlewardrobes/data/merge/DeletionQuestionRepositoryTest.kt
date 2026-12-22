package io.github.kebasaa.littlewardrobes.data.merge

import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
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

/** A child or pregnancy that was deleted on phone "a" is deleted on "b" only if the user agrees (CHD-10). */
@RunWith(RobolectricTestRunner::class)
class DeletionQuestionRepositoryTest {
    @get:Rule
    val phones = SyncPhones()

    private val a by lazy { phones.add("a") }
    private val b by lazy { phones.add("b") }
    private val c by lazy { phones.add("c") }

    private val anna = ProfileKey(ProfileKind.CHILD, "anna")

    private fun SyncPhone.later(): SyncPhone = phones.later(this)

    private suspend fun SyncPhone.open(): List<DeletionQuestion> = questions.open.first()

    /** Anna and Ben with a measurement each, on these phones. Anna's has a photo, which is on "a" and "b". */
    private suspend fun addChildren(vararg others: SyncPhone) {
        for (child in listOf("anna", "ben")) {
            a.addChild(child, child)
            a.measure("m-$child", child)
        }
        syncAll(a, *others)
        val photo = a.addPhoto("photo")
        a.mediaStore.attach(photo.id, Tables.MEASUREMENT, "m-anna")
        b.addPhoto("photo")
        syncAll(a, *others)
    }

    @Test
    fun nothingIsDeletedWithoutAsking() = runTest {
        addChildren(b)
        val before = b.rows()
        a.later().erasure.eraseChild("anna")
        sync(a, b)

        assertEquals(before, b.rows())
        // One question, and not one for each of the rows.
        assertEquals(listOf(DeletionQuestion(anna, deletedBy = "a")), b.open())
        assertEquals(0, b.conflicts().size)
        assertEquals(emptyList<DeletionQuestion>(), a.open())
        assertNull(a.child("anna"))
    }

    @Test
    fun yesDeletesEverythingHereToo() = runTest {
        addChildren(b)
        val photo = b.db.mediaAssetDao().findAll().single()
        assertNotNull(b.mediaStore.fileOf(photo))
        a.later().erasure.eraseChild("anna")
        sync(a, b)
        b.questions.delete(anna)

        assertFalse(b.isStored(Tables.CHILD, "anna"))
        assertFalse(b.isStored(Tables.MEASUREMENT, "m-anna"))
        assertNull(b.mediaStore.fileOf(photo))
        assertTrue(b.isStored(Tables.MEASUREMENT, "m-ben"))
        assertEquals(emptyList<DeletionQuestion>(), b.open())

        // Nobody is asked again, in either direction, also if everything is read again.
        val rows = a.rows()
        repeat(2) {
            syncAll(a, b)
            assertEquals(rows, a.rows())
            assertEquals(rows, b.rows())
            assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open())
            a.cursors.clear()
            b.cursors.clear()
        }
        // A second answer does nothing.
        b.questions.delete(anna)
        assertEquals(rows, b.rows())
    }

    @Test
    fun noKeepsItHereAndItNeverGoesBack() = runTest {
        addChildren(b)
        a.later().erasure.eraseChild("anna")
        sync(a, b)
        b.questions.keep(anna)
        assertEquals(emptyList<DeletionQuestion>(), b.open())

        // Anna goes on only on "b", Ben on both.
        b.later().rename("anna", "Annie")
        b.measure("m-anna-2", "anna")
        b.mediaStore.attach(b.addPhoto("new photo").id, Tables.MEASUREMENT, "m-anna-2")
        b.measure("m-ben-2", "ben")
        a.later().rename("ben", "Benno")
        repeat(2) {
            syncAll(a, b)
            assertEquals("Annie", b.child("anna")?.name)
            assertEquals("Benno", b.child("ben")?.name)
            assertEquals(emptyList<DeletionQuestion>(), b.open())
            assertTrue(a.isStored(Tables.MEASUREMENT, "m-ben-2"))
            val annas = a.rows().filter { it.row.id == "anna" || it.row.id.startsWith("m-anna") }
            assertEquals(emptyList<TableRow>(), annas)
            assertEquals(emptyList<String>(), a.db.mediaAssetDao().findAll().map { it.id })
            a.cursors.clear()
            b.cursors.clear()
        }
    }

    /** The answer can wait, and the phones go on syncing. */
    @Test
    fun theQuestionStaysOpenUntilItIsAnswered() = runTest {
        addChildren(b)
        a.later().erasure.eraseChild("anna")
        sync(a, b)
        b.later().rename("anna", "Annie")
        syncAll(a, b)
        assertEquals(listOf(DeletionQuestion(anna, "a")), b.open())
        assertEquals("Annie", b.child("anna")?.name)
        assertFalse(a.isStored(Tables.CHILD, "anna"))
    }

    @Test
    fun theQuestionAndTheAnswerAreThereAfterARestart() = runTest {
        a.addChild("anna", "Anna")
        val first = phones.add("b", file = "restart.db")
        sync(a, first)
        a.later().erasure.eraseChild("anna")
        sync(a, first)
        first.db.close()

        val second = phones.add("b", file = "restart.db")
        assertEquals(listOf(DeletionQuestion(anna, "a")), second.open())
        second.questions.keep(anna)
        second.db.close()

        val third = phones.add("b", file = "restart.db")
        sync(a, third)
        assertEquals(emptyList<DeletionQuestion>(), third.open())
        assertEquals("Anna", third.child("anna")?.name)
    }

    /** "a" deletes, "c" has said no, "b" says yes: "c" hears of the same deletion again, from "b". */
    @Test
    fun aThirdPhoneIsAskedOnlyOnce() = runTest {
        addChildren(b, c)
        a.later().erasure.eraseChild("anna")
        sync(a, b)
        sync(a, c)
        c.questions.keep(anna)
        b.questions.delete(anna)
        syncAll(a, b, c)

        assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open() + c.open())
        assertNotNull(c.child("anna"))
        assertFalse(a.isStored(Tables.CHILD, "anna"))
        assertFalse(b.isStored(Tables.CHILD, "anna"))
    }

    /** "b" hears of it only from "c", which keeps the child and has no deletion to pass on. */
    @Test
    fun whoeverKeepsTheChildPassesItOn() = runTest {
        addChildren(b, c)
        a.later().erasure.eraseChild("anna")
        sync(a, c)
        c.questions.keep(anna)
        c.later().rename("anna", "Annie")
        sync(b, c)
        assertEquals("Annie", b.child("anna")?.name)
        assertEquals(emptyList<DeletionQuestion>(), b.open())
        // Later it is asked too.
        sync(a, b)
        assertEquals(listOf(DeletionQuestion(anna, "a")), b.open())
    }

    @Test
    fun deletedOnBothPhonesIsNoQuestion() = runTest {
        addChildren(b)
        a.later().erasure.eraseChild("anna")
        b.later().erasure.eraseChild("anna")
        syncAll(a, b)
        assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open())
        assertEquals(a.rows(), b.rows())
    }

    /** The record of copied clothes belongs to both children, and goes with the first one that is deleted. */
    @Test
    fun theHistoryWithAnotherChildDoesNotComeBack() = runTest {
        addChildren(b)
        a.writer.add(
            a.tables.inventoryTransfers,
            InventoryTransferEntity("copy", "anna", "ben", TransferMode.COPY, SyncPhone.day, "{}", lineCount = 1),
        )
        syncAll(a, b)
        a.later().erasure.eraseChild("anna")
        b.later().writer.add(
            b.tables.inventoryTransfers,
            InventoryTransferEntity("copy-2", "anna", "ben", TransferMode.COPY, SyncPhone.day, "{}", lineCount = 1),
        )
        sync(a, b)
        b.questions.keep(anna)
        syncAll(a, b)

        assertTrue(b.isStored(Tables.INVENTORY_TRANSFER, "copy"))
        assertTrue(b.isStored(Tables.INVENTORY_TRANSFER, "copy-2"))
        assertFalse(a.isStored(Tables.INVENTORY_TRANSFER, "copy"))
        assertFalse(a.isStored(Tables.INVENTORY_TRANSFER, "copy-2"))
        assertNotNull(a.child("ben"))
    }

    // Pregnancies

    private suspend fun addPregnancy(babyCount: Int): String {
        val id = a.pregnancies.create(PregnancyDetails(babyCount = babyCount, names = List(babyCount) { null })).id
        syncAll(a, b)
        return id
    }

    private suspend fun addBirths(pregnancyId: String, vararg babies: Int) {
        a.later().pregnancies.recordBirth(pregnancyId, babies.associateWith { BabyBirth(SyncPhone.day, "Baby $it") })
        syncAll(a, b)
    }

    @Test
    fun aPregnancyWithItsBabiesIsOneQuestion() = runTest {
        val id = addPregnancy(babyCount = 2)
        val profile = ProfileKey(ProfileKind.PREGNANCY, id)
        a.later().erasure.erasePregnancy(id)
        sync(a, b)
        assertEquals(listOf(DeletionQuestion(profile, "a")), b.open())

        b.questions.delete(profile)
        assertFalse(b.isStored(Tables.PREGNANCY, id))
        assertFalse(b.isStored(Tables.CHILD, FixedIds.expectedBaby(id, 2)))
        syncAll(a, b)
        assertEquals(a.rows(), b.rows())
        assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open())
    }

    @Test
    fun aPregnancyThatIsKeptStaysWithItsBabies() = runTest {
        val id = addPregnancy(babyCount = 2)
        a.later().erasure.erasePregnancy(id)
        sync(a, b)
        b.questions.keep(ProfileKey(ProfileKind.PREGNANCY, id))
        // A baby that "a" has never heard of.
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        b.later().pregnancies.update(id, two, PregnancyDetails(babyCount = 3, names = listOf(null, null, "Mia")))
        syncAll(a, b)

        assertEquals(emptyList<DeletionQuestion>(), b.open())
        assertEquals("Mia", b.child(FixedIds.expectedBaby(id, 3))?.name)
        assertEquals(setOf(Tables.HOUSEHOLD), a.rows().map { it.table }.toSet())
    }

    /** Its pregnancy was deleted with it, and so was the baby that was set aside before, without any records. */
    @Test
    fun anOnlyChildIsOneQuestionToo() = runTest {
        val id = addPregnancy(babyCount = 2)
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        a.later().pregnancies.update(id, two, PregnancyDetails(names = listOf(null), setAside = setOf(2)))
        addBirths(id, 1)
        val child = ProfileKey(ProfileKind.CHILD, FixedIds.expectedBaby(id, 1))
        a.later().erasure.eraseChild(child.id)
        sync(a, b)
        assertEquals(listOf(DeletionQuestion(child, "a")), b.open())

        b.questions.delete(child)
        assertEquals(setOf(Tables.HOUSEHOLD), b.rows().map { it.table }.toSet())
        assertEquals(emptyList<DeletionQuestion>(), b.open())
    }

    /** First the child, then the pregnancy that stayed for the other twin: both are followed at once (SYNC-15). */
    @Test
    fun oneDeletionAfterTheOtherIsFollowed() = runTest {
        val id = addPregnancy(babyCount = 2)
        addBirths(id, 1)
        a.later().erasure.eraseChild(FixedIds.expectedBaby(id, 1))
        a.later().erasure.erasePregnancy(id)
        sync(a, b)

        b.questions.followAll()

        assertEquals(setOf(Tables.HOUSEHOLD), b.rows().map { it.table }.toSet())
        assertEquals(emptyList<DeletionQuestion>(), b.open())
    }

    @Test
    fun aTwinIsAskedAboutAndLeavesTheOtherOne() = runTest {
        val id = addPregnancy(babyCount = 3)
        addBirths(id, 1, 2, 3)
        val twin = ProfileKey(ProfileKind.CHILD, FixedIds.expectedBaby(id, 1))
        a.later().erasure.eraseChild(twin.id)
        syncAll(a, b)
        assertEquals(listOf(DeletionQuestion(twin, "a")), b.open())
        // Nobody is missing on the phone that has not answered yet.
        assertEquals(listOf(1, 2, 3), b.pregnancies.pregnancy(id).first()?.babyNumbers)

        b.questions.delete(twin)
        syncAll(a, b)
        assertEquals(a.rows(), b.rows())
        assertEquals(listOf(2, 3), b.pregnancies.pregnancy(id).first()?.babyNumbers)
        assertEquals(2, b.db.pregnancyDao().findById(id)?.babyCount)
        assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open())
    }

    @Test
    fun aTwinThatIsKeptStaysWithThePregnancy() = runTest {
        val id = addPregnancy(babyCount = 2)
        addBirths(id, 1, 2)
        val twin = FixedIds.expectedBaby(id, 1)
        a.later().erasure.eraseChild(twin)
        sync(a, b)
        b.questions.keep(ProfileKey(ProfileKind.CHILD, twin))
        b.later().rename(twin, "Annie")
        syncAll(a, b)

        assertEquals(listOf(1, 2), b.pregnancies.pregnancy(id).first()?.babyNumbers)
        assertEquals(listOf(2), a.pregnancies.pregnancy(id).first()?.babyNumbers)
        assertFalse(a.isStored(Tables.CHILD, twin))
        assertEquals(emptyList<DeletionQuestion>(), a.open() + b.open())
    }
}
