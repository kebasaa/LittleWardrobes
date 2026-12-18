package io.github.kebasaa.littlewardrobes.ui.settings.notifications

import android.app.Instrumentation
import android.app.NotificationManager
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderSettings
import io.github.kebasaa.littlewardrobes.notifications.NotificationChannels
import io.github.kebasaa.littlewardrobes.notifications.SizeReminderNotification
import io.github.kebasaa.littlewardrobes.notifications.SizeRequest
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings > Size reminders, and what a tapped notification opens, in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class SizeRemindersTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int): String = app.getString(id)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun symbol(@StringRes id: Int): SemanticsMatcher = hasContentDescription(text(id)) and hasClickAction()

    private fun switch(name: String): SemanticsMatcher = hasText(name) and isToggleable()

    private fun weeks(count: Int): SemanticsMatcher =
        hasText(app.resources.getQuantityString(R.plurals.size_reminders_weeks, count, count))

    /** A size in the row of the wardrobe. */
    private fun tile(size: String): SemanticsMatcher =
        hasContentDescription("Size $size,", substring = true) and isSelectable()

    private fun waitUntilGone(matcher: SemanticsMatcher) =
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

    private fun settings(): SizeReminderSettings = runBlocking { app.container.sizeReminders.settings.first() }

    private fun openSettings() {
        compose.waitFor(symbol(R.string.more_options)).performClick()
        compose.waitFor(button(R.string.menu_settings)).performClick()
        // Appears once its stored settings are read.
        compose.waitFor(hasText(text(R.string.theme_dark)))
    }

    /** Robolectric lets every app notify, so nothing is asked. */
    @Test
    fun aReminderIsTurnedOnForOneChild() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        ActivityScenario.launch(MainActivity::class.java).use {
            openSettings()
            compose.waitFor(switch("Anna")).performScrollTo().assertIsOff()
            compose.onNode(hasText(text(R.string.size_reminders_weeks_title))).assertDoesNotExist()

            compose.onNode(switch("Ben")).performScrollTo().assertIsOff().performClick()
            compose.waitFor(weeks(6)).performScrollTo().assertIsDisplayed()
            compose.onNode(switch("Ben")).assertIsOn()
            compose.onNode(switch("Anna")).assertIsOff()
            assertEquals(SizeReminderSettings(setOf(ben), 6), settings())

            listOf(8, 10, 12).forEach { count ->
                compose.onNode(symbol(R.string.size_reminders_weeks_more)).performScrollTo().performClick()
                compose.waitFor(weeks(count))
            }
            compose.onNode(hasContentDescription(text(R.string.size_reminders_weeks_more))).assertIsNotEnabled()
            compose.onNode(hasContentDescription(text(R.string.size_reminders_weeks_less))).assertIsEnabled()

            compose.onNode(switch("Ben")).performScrollTo().performClick()
            waitUntilGone(hasText(text(R.string.size_reminders_weeks_title)))
            assertEquals(SizeReminderSettings(emptySet(), 12), settings())
        }
    }

    /** The parents have turned these notifications off in the settings of the phone. */
    @Test
    fun withoutNotificationsItStaysOffAndSaysWhy() {
        blockSizeReminders(app)
        app.addChild("Anna")
        ActivityScenario.launch(MainActivity::class.java).use {
            openSettings()
            compose.waitFor(switch("Anna")).performScrollTo()
            compose.onNode(hasText(text(R.string.photos_reminder_refused))).assertDoesNotExist()
            compose.onNode(switch("Anna")).performClick()
            compose.waitFor(hasText(text(R.string.photos_reminder_refused))).performScrollTo().assertIsDisplayed()
            compose.onNode(button(R.string.photos_reminder_settings)).performScrollTo().assertIsDisplayed()
            compose.onNode(switch("Anna")).assertIsOff()
            assertEquals(emptySet<String>(), settings().childIds)
        }
    }

    /** PREG-11: an expected baby is not offered either. */
    @Test
    fun withoutAChildThereIsNoSuchSection() {
        app.addPregnancy()
        ActivityScenario.launch(MainActivity::class.java).use {
            openSettings()
            compose.waitFor(hasText(text(R.string.pregnancy_settings_title)))
            compose.waitForIdle()
            compose.onNode(hasText(text(R.string.size_reminders_title))).assertDoesNotExist()
        }
    }

    // A tapped notification

    @Test
    fun itOpensTheWardrobeOfThatChildOnTheSize() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        app.recordSize(ben, "eu74")
        ActivityScenario.launch<MainActivity>(SizeReminderNotification.intent(app, SizeRequest(ben, "eu80"))).use {
            compose.waitFor(tile("80") and isSelected()).assertIsDisplayed()
            assertEquals(ben, runBlocking { app.container.profiles.currentChild.first() }?.id)
            // As after a tap on the size: another one can be chosen.
            compose.onNode(tile("74")).performScrollTo().performClick()
            compose.waitFor(tile("74") and isSelected()).assertIsDisplayed()
        }
    }

    /** What may be typed into an open screen stays below the wardrobe. */
    @Test
    fun itOpensOnTopOfAnotherScreenInTheOpenApp() {
        val anna = app.addChild("Anna").id
        app.recordSize(anna, "eu74")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(tile("74") and isSelected())
            openSettings()
            scenario.onActivity { activity ->
                val intent = SizeReminderNotification.intent(app, SizeRequest(anna, "eu80"))
                Instrumentation().callActivityOnNewIntent(activity, intent)
            }
            compose.waitFor(tile("80") and isSelected()).assertIsDisplayed()
            // Not again after turning the phone.
            compose.onNode(tile("74")).performScrollTo().performClick()
            compose.waitFor(tile("74") and isSelected())
            scenario.recreate()
            compose.waitFor(tile("74") and isSelected()).assertIsDisplayed()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitFor(hasText(text(R.string.theme_dark))).assertExists()
        }
    }

    /** The notification can be older than that: then the app opens as always. */
    @Test
    fun forAnArchivedOrUnknownChildTheAppJustOpens() {
        val anna = app.addChild("Anna").id
        app.recordSize(anna, "eu74")
        val ben = app.addChild("Ben").id
        runBlocking { app.container.children.archive(ben) }
        listOf(ben, "unknown").forEach { childId ->
            val intent = SizeReminderNotification.intent(app, SizeRequest(childId, "eu92"))
            ActivityScenario.launch<MainActivity>(intent).use {
                compose.waitFor(tile("74") and isSelected()).assertIsDisplayed()
            }
        }
    }
}

/** As the parents can do it in the settings of the phone. */
internal fun blockSizeReminders(app: LittleWardrobesApp) {
    app.getSystemService(NotificationManager::class.java)
        .getNotificationChannel(NotificationChannels.SIZE_REMINDERS)
        .importance = NotificationManager.IMPORTANCE_NONE
}
