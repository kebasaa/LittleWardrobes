package io.github.kebasaa.littlewardrobes.notifications

import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminder
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What is scheduled and shown, without WorkManager, which is not there in tests. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class SizeReminderNotificationTest {
    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()
    private val manager: NotificationManager = app.getSystemService(NotificationManager::class.java)

    /** The children with a notification. */
    private fun shown(): Set<String> = manager.activeNotifications.map { it.tag }.toSet()

    /** What is planned while [active] changes: true for the next look, false for none. */
    private fun plans(active: Flow<Set<String>>): List<Boolean> {
        val plans = mutableListOf<Boolean>()
        runBlocking { followSizeReminders(app, active) { isAnyOn -> plans += isAnyOn } }
        return plans
    }

    /** "Done when" of WP-6.3. */
    @Test
    fun aFreshInstallSchedulesNothingAndShowsNothing() {
        val reminders = app.container.sizeReminders
        assertEquals(listOf(false), plans(reminders.active.take(1)))

        app.addChild("Anna")
        assertEquals(listOf(false), plans(reminders.active.take(1)))
        assertEquals(emptyList<SizeReminder>(), runBlocking { reminders.takeDue(LocalDate.now()) })
        assertEquals(0, shadowOf(manager).size())
    }

    @Test
    fun itIsScheduledWhileAReminderIsOn() {
        val anna = app.addChild("Anna").id
        val reminders = app.container.sizeReminders
        runBlocking { reminders.setOn(anna, true) }
        assertEquals(listOf(true), plans(reminders.active.take(1)))
        runBlocking { app.container.children.archive(anna) }
        assertEquals(listOf(false), plans(reminders.active.take(1)))
    }

    /** Turned off, archived, or the birth was undone. A photo reminder is something else. */
    @Test
    fun theNotificationGoesWithTheReminder() {
        listOf("anna", "ben", "mia").forEach { SizeReminderNotification.show(app, SizeReminder(it, "eu80", 0)) }
        PhotoReminderNotification.show(app, "anna")
        assertEquals(4, shadowOf(manager).size())

        assertEquals(listOf(true, true), plans(flowOf(setOf("anna", "ben"), setOf("ben"))))
        assertEquals(setOf("anna", "ben"), shown())
        assertEquals(2, shadowOf(manager).size())

        assertEquals(listOf(false), plans(flowOf(emptySet<String>())))
        assertEquals(setOf("anna"), shown())
        PhotoReminderNotification.cancel(app, "anna")
        assertEquals(0, shadowOf(manager).size())
    }

    /** It can be read on a locked phone: no name, and not which size. */
    @Test
    fun theTextIsNeutral() {
        fun textOf(missing: Int): Pair<String, String> {
            SizeReminderNotification.show(app, SizeReminder("anna", "eu80", missing))
            val notification = shadowOf(shadowOf(manager).allNotifications.single())
            return notification.contentTitle.toString() to notification.contentText.toString()
        }
        val title = app.getString(R.string.size_reminders_notification_title)
        assertEquals(title to "It may be needed soon.", textOf(0))
        assertEquals(title to "It may be needed soon. 1 piece is still missing.", textOf(1))
        assertEquals(title to "It may be needed soon. 3 pieces are still missing.", textOf(3))
    }

    @Test
    fun aTapAsksForTheWardrobeOfTheChildOnTheSize() {
        SizeReminderNotification.show(app, SizeReminder("anna", "eu80", 2))
        SizeReminderNotification.show(app, SizeReminder("ben", "eu92", 0))
        val intents = shadowOf(manager).allNotifications.map { shadowOf(it.contentIntent).savedIntent }
        assertEquals(
            setOf(SizeRequest("anna", "eu80"), SizeRequest("ben", "eu92")),
            intents.map { SizeReminderNotification.requestOf(it) }.toSet(),
        )
        // Neither reminder is taken for the other one.
        assertNull(PhotoReminderNotification.childIdOf(intents.first()))
        assertNull(SizeReminderNotification.requestOf(PhotoReminderNotification.intent(app, "anna")))
        assertNull(SizeReminderNotification.requestOf(Intent(Intent.ACTION_MAIN)))
    }
}
