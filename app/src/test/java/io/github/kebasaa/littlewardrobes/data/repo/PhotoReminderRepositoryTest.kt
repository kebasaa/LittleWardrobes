package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The days themselves are tested in PhotoScheduleTest. */
@RunWith(RobolectricTestRunner::class)
class PhotoReminderRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var reminders: PhotoReminderRepository

    private val birth = LocalDate.of(2025, 1, 10)
    private val today = LocalDate.of(2026, 3, 1)
    private val march = LocalDate.of(2026, 3, 10)
    private val april = LocalDate.of(2026, 4, 10)

    @Before
    fun createRepository() {
        reminders = PhotoReminderRepository(phone.db)
    }

    private suspend fun addChild(id: String, birthDate: LocalDate? = birth) =
        phone.writer.add(phone.tables.children, ChildEntity(id, birthDate = birthDate))

    /** As the merge engine stores it too, if the other phone added it. */
    private suspend fun addPhoto(id: String, date: LocalDate, childId: String = "anna") = phone.writer.add(
        phone.tables.timelineEvents,
        TimelineEventEntity(id, childId, date, TimelineEventType.CHILD_PHOTO),
    )

    private suspend fun reminder(childId: String = "anna", day: LocalDate = today): PhotoReminderState =
        reminders.reminder(childId, day).first()

    @Test
    fun aPhoneWithViewingOnlyIsNotReminded() = runTest {
        var isViewer = false
        reminders = PhotoReminderRepository(phone.db) { isViewer }
        addChild("anna")
        reminders.turnOn("anna", PhotoInterval.MONTH, today)

        isViewer = true
        assertFalse(reminders.isAnyOn(april))
        assertEquals(emptyList<String>(), reminders.takeDue(april))

        // Nothing is used up meanwhile.
        isViewer = false
        assertEquals(listOf("anna"), reminders.takeDue(april))
    }

    @Test
    fun itIsOffUntilItIsTurnedOn() = runTest {
        addChild("anna")
        addChild("ben")
        assertEquals(PhotoReminderState(PhotoInterval.MONTH, nextDue = null), reminder())
        assertFalse(reminders.isAnyOn(today))

        reminders.turnOn("anna", PhotoInterval.MONTH, today)
        assertEquals(PhotoReminderState(PhotoInterval.MONTH, march), reminder())
        assertFalse(reminder("ben").isOn)
        assertTrue(reminders.isAnyOn(today))

        // Off again, it remembers the interval.
        reminders.turnOn("anna", PhotoInterval.WEEK, today)
        assertEquals(PhotoReminderState(PhotoInterval.WEEK, today.plusDays(7)), reminder())
        reminders.turnOff("anna")
        assertEquals(PhotoReminderState(PhotoInterval.WEEK, nextDue = null), reminder())
        assertFalse(reminders.isAnyOn(today))
        assertEquals(emptyList<String>(), reminders.takeDue(april))
    }

    @Test
    fun itIsDueOnceForEachInterval() = runTest {
        addChild("anna")
        addChild("ben", birth.plusDays(5))
        listOf("anna", "ben").forEach { reminders.turnOn(it, PhotoInterval.MONTH, today) }

        assertEquals(emptyList<String>(), reminders.takeDue(march.minusDays(1)))
        assertEquals(listOf("anna"), reminders.takeDue(march))
        assertEquals(emptyList<String>(), reminders.takeDue(march))
        assertEquals(april, reminder(day = march).nextDue)
        // The phone was off on the day itself.
        assertEquals(listOf("ben"), reminders.takeDue(march.plusDays(8)))
        assertEquals(april.plusDays(5), reminder("ben", march.plusDays(8)).nextDue)
    }

    @Test
    fun aPhotoFromEitherPhoneCountsForTheNextDay() = runTest {
        addChild("anna")
        reminders.turnOn("anna", PhotoInterval.MONTH, today)
        addPhoto("photo", march.minusDays(2))

        assertEquals(april, reminder(day = march).nextDue)
        assertEquals(emptyList<String>(), reminders.takeDue(march))

        // It was removed again, so the photo of this month is still missing.
        phone.writer.remove(phone.tables.timelineEvents, "photo")
        assertEquals(march, reminder(day = march).nextDue)
        assertEquals(listOf("anna"), reminders.takeDue(march))
    }

    @Test
    fun thereIsNoneForAnExpectedOrAnArchivedChild() = runTest {
        addChild("expected", birthDate = null)
        reminders.turnOn("expected", PhotoInterval.MONTH, today)
        assertFalse(reminder("expected").isOn)

        addChild("anna")
        reminders.turnOn("anna", PhotoInterval.MONTH, today)
        phone.writer.update(phone.tables.children, "anna") { it.copy(archivedAt = Instant.ofEpochMilli(5)) }
        assertFalse(reminders.isAnyOn(today))
        assertEquals(emptyList<String>(), reminders.takeDue(march))
    }

    /** After a birth that was undone (B11): silent without a date of birth, and back with the next one. */
    @Test
    fun itWaitsWhileTheChildHasNoDateOfBirth() = runTest {
        addChild("anna")
        reminders.turnOn("anna", PhotoInterval.MONTH, today)
        phone.writer.update(phone.tables.children, "anna") { it.copy(birthDate = null) }
        assertFalse(reminder().isOn)
        assertFalse(reminders.isAnyOn(march))
        assertEquals(emptyList<String>(), reminders.takeDue(march))

        phone.writer.update(phone.tables.children, "anna") { it.copy(birthDate = birth.plusDays(2)) }
        assertTrue(reminders.isAnyOn(march))
        assertEquals(march.plusDays(2), reminder(day = march).nextDue)
        assertEquals(listOf("anna"), reminders.takeDue(march.plusDays(2)))
    }
}
