package io.github.kebasaa.littlewardrobes.data.db

import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChildAndPregnancyDaoTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val children get() = phone.db.childDao()

    private val day = LocalDate.of(2026, 1, 10)

    private suspend fun add(child: ChildEntity) = phone.writer.add(phone.tables.children, child)

    private suspend fun addPregnancy(id: String, status: PregnancyStatus = PregnancyStatus.ONGOING) =
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity(id, status = status))

    private suspend fun addExpectedBaby(pregnancyId: String, babyIndex: Int = 1) = add(
        ChildEntity(FixedIds.expectedBaby(pregnancyId, babyIndex), pregnancyId = pregnancyId, babyIndex = babyIndex),
    )

    @Test
    fun childrenAreListedInTheirOrder() = runTest {
        val second = add(ChildEntity("second", birthDate = day, sortOrder = 2))
        val first = add(ChildEntity("first", birthDate = day, sortOrder = 1))
        val archived = add(ChildEntity("archived", birthDate = day, archivedAt = Instant.ofEpochMilli(5)))
        add(ChildEntity("removed", birthDate = day))
        phone.writer.remove(phone.tables.children, "removed")

        assertEquals(listOf(first, second), children.observeChildren().first())
        assertEquals(listOf(archived), children.observeArchivedChildren().first())
        assertEquals(archived, children.observeById("archived").first())
        assertNull(children.observeById("removed").first())
        assertNotNull(children.findById("removed"))
    }

    @Test
    fun expectedBabiesAreKeptApart() = runTest {
        val child = add(ChildEntity("child", birthDate = day))
        addPregnancy("ongoing")
        val twinB = addExpectedBaby("ongoing", 2)
        val twinA = addExpectedBaby("ongoing", 1)
        addPregnancy("closed", PregnancyStatus.CLOSED)
        val hidden = addExpectedBaby("closed")

        assertEquals(listOf(child), children.observeChildren().first())
        assertEquals(emptyList<ChildEntity>(), children.observeArchivedChildren().first())
        assertEquals(listOf(twinA, twinB), children.observeExpectedBabies().first())
        // Closing hides the baby but keeps its profile, for Settings.
        assertEquals(listOf(hidden), children.observeExpectedBabiesOf("closed").first())
    }

    @Test
    fun aBabyNoLongerCountedIsKeptInThePregnancy() = runTest {
        addPregnancy("p")
        val first = addExpectedBaby("p", 1)
        val second = addExpectedBaby("p", 2)
        phone.writer.update(phone.tables.children, second.id) { it.copy(archivedAt = Instant.ofEpochMilli(5)) }

        assertEquals(listOf(first), children.observeExpectedBabies().first())
        assertEquals(listOf(first), children.observeExpectedBabiesOf("p").first())
        assertEquals(listOf(first.id, second.id), children.observeByPregnancy("p").first().map { it.id })
        assertEquals(emptyList<ChildEntity>(), children.observeArchivedChildren().first())
    }

    /** The birth only sets fields: the same row moves from one list to the other. */
    @Test
    fun aBornBabyIsAChild() = runTest {
        addPregnancy("p")
        val baby = addExpectedBaby("p")
        phone.writer.update(phone.tables.children, baby.id) { it.copy(birthDate = day) }
        phone.writer.update(phone.tables.pregnancies, "p") { it.copy(status = PregnancyStatus.BORN) }

        assertEquals(listOf(baby.id), children.observeChildren().first().map { it.id })
        assertEquals(emptyList<ChildEntity>(), children.observeExpectedBabies().first())
        val pregnancies = phone.db.pregnancyDao()
        assertEquals(listOf("p"), pregnancies.observeByStatus(PregnancyStatus.BORN).first().map { it.id })
        assertEquals(emptyList<PregnancyEntity>(), pregnancies.observeByStatus(PregnancyStatus.ONGOING).first())
        assertEquals(listOf("p"), pregnancies.observeAll().first().map { it.id })
    }

    @Test
    fun entriesComeWithTheValuesOfEachBaby() = runTest {
        suspend fun addEntry(id: String, date: LocalDate, pregnancyId: String = "p") = phone.writer.add(
            phone.tables.pregnancyEntries,
            PregnancyEntryEntity(id, pregnancyId, date, PregnancyEntryKind.ULTRASOUND),
        )

        suspend fun addValues(entryId: String, babyIndex: Int, heartRate: Int) = phone.writer.add(
            phone.tables.pregnancyBabyValues,
            PregnancyBabyValuesEntity(
                id = FixedIds.pregnancyBabyValues(entryId, babyIndex),
                entryId = entryId,
                babyIndex = babyIndex,
                heartRateBpm = heartRate,
            ),
        )

        val late = addEntry("late", day.plusDays(30))
        val early = addEntry("early", day)
        addEntry("other", day, pregnancyId = "q")
        addEntry("removed", day)
        val secondBaby = addValues("late", 2, 150)
        val firstBaby = addValues("late", 1, 140)
        addValues("other", 1, 130)
        addValues("removed", 1, 120)
        phone.writer.remove(phone.tables.pregnancyEntries, "removed")
        // The same baby again is the same row.
        assertEquals(firstBaby, addValues("late", 1, 145))

        val entries = phone.db.pregnancyEntryDao()
        assertEquals(
            listOf(
                PregnancyEntryWithBabyValues(early, emptyList()),
                PregnancyEntryWithBabyValues(late, listOf(firstBaby, secondBaby)),
            ),
            entries.observeWithBabyValues("p").first(),
        )

        phone.writer.remove(phone.tables.pregnancyBabyValues, firstBaby.id)
        val values = phone.db.pregnancyBabyValuesDao()
        assertEquals(listOf(secondBaby), values.observeByEntry("late").first())
        assertNull(values.observeById(firstBaby.id).first())
        assertEquals(secondBaby, values.observeById(secondBaby.id).first())
    }
}
