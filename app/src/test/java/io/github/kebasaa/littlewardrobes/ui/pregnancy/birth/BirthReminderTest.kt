package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the reminder around the due date appears (PREG-15), with fixed dates. */
@RunWith(RobolectricTestRunner::class)
class BirthReminderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dueDate = LocalDate.of(2027, 4, 7)
    private val ongoing = PregnancyEntity("p", dueDate = dueDate)

    private fun isDue(
        today: LocalDate,
        pregnancy: PregnancyEntity = ongoing,
        answers: BirthReminderAnswers = BirthReminderAnswers(),
    ): Boolean = isBirthReminderDue(pregnancy, today, answers)

    @Test
    fun fromTwoWeeksBeforeTheDueDateUntilTwoWeeksAfterIt() {
        assertFalse(isDue(LocalDate.of(2027, 3, 23)))
        assertTrue(isDue(LocalDate.of(2027, 3, 24)))
        assertTrue(isDue(dueDate))
        assertTrue(isDue(LocalDate.of(2027, 4, 21)))
        assertFalse(isDue(LocalDate.of(2027, 4, 22)))
    }

    @Test
    fun aCorrectedDueDateMovesThePeriod() {
        val corrected = ongoing.copy(dueDate = dueDate.plusDays(5))
        assertFalse(isDue(LocalDate.of(2027, 3, 28), corrected))
        assertTrue(isDue(LocalDate.of(2027, 3, 29), corrected))
        assertTrue(isDue(LocalDate.of(2027, 4, 26), corrected))
        assertFalse(isDue(LocalDate.of(2027, 4, 27), corrected))
    }

    @Test
    fun neverWithoutADueDate() {
        assertFalse(isDue(dueDate, ongoing.copy(dueDate = null)))
    }

    @Test
    fun neverForAClosedOrCompletedPregnancy() {
        listOf(PregnancyStatus.CLOSED, PregnancyStatus.BORN).forEach { status ->
            assertFalse(isDue(dueDate, ongoing.copy(status = status)))
        }
    }

    @Test
    fun laterMeansTheNextDay() {
        val later = BirthReminderAnswers(answeredOn = mapOf("p" to dueDate))
        assertFalse(isDue(dueDate, answers = later))
        assertTrue(isDue(dueDate.plusDays(1), answers = later))
        // Another pregnancy has not been answered.
        assertTrue(isDue(dueDate, PregnancyEntity("q", dueDate = dueDate), later))
    }

    @Test
    fun notAgainIsForTheWholePregnancyAlsoWithACorrectedDueDate() {
        val never = BirthReminderAnswers(switchedOff = setOf("p"))
        assertFalse(isDue(dueDate, answers = never))
        assertFalse(isDue(dueDate.plusDays(10), ongoing.copy(dueDate = dueDate.plusDays(10)), never))
        assertTrue(isDue(dueDate, PregnancyEntity("q", dueDate = dueDate), never))
    }

    @Test
    fun theAnswersAreKept() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = BirthReminderStore(
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { File(folder.root, "birth_reminder.preferences_pb") },
                ),
            )
            assertEquals(BirthReminderAnswers(), store.answers.first())

            store.setAnswered("p", dueDate)
            store.setAnswered("q", dueDate)
            store.setAnswered("p", dueDate.plusDays(1))
            store.switchOff("r")
            assertEquals(
                BirthReminderAnswers(mapOf("p" to dueDate.plusDays(1), "q" to dueDate), setOf("r")),
                store.answers.first(),
            )
        } finally {
            scope.cancel()
        }
    }
}
